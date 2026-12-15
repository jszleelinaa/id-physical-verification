package com.idverify.verification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.common.crypto.DamoJsonCodec;
import com.idverify.exception.CryptoException;
import com.idverify.exception.DuplicateTransactionException;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.InvalidRequestException;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.queue.redis.RedisStreamProducer;
import com.idverify.session.ActiveSession;
import com.idverify.session.EncryptedPayload;
import com.idverify.session.WebSessionService;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.IdentityFields;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.CopyCheckTask;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import com.idverify.verification.repository.IdVerificationStateRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class IdVerificationService {

    private static final Logger log = LoggerFactory.getLogger(IdVerificationService.class);

    private final WebSessionService webSessionService;
    private final JobAccessService jobAccessService;
    private final IdVerificationStateRepository repository;
    private final RedisStreamProducer producer;
    private final CopyCheckService copyCheckService;
    private final OcrService ocrService;
    private final ConfirmService confirmService;
    private final RegistrationService registrationService;
    private final DamoJsonCodec damoJsonCodec;
    private final ObjectMapper objectMapper;
    private final IdVerificationProperties properties;
    private final Clock clock;

    public IdVerificationService(
            WebSessionService webSessionService,
            JobAccessService jobAccessService,
            IdVerificationStateRepository repository,
            RedisStreamProducer producer,
            CopyCheckService copyCheckService,
            OcrService ocrService,
            ConfirmService confirmService,
            RegistrationService registrationService,
            DamoJsonCodec damoJsonCodec,
            ObjectMapper objectMapper,
            IdVerificationProperties properties,
            Clock clock) {
        this.webSessionService = webSessionService;
        this.jobAccessService = jobAccessService;
        this.repository = repository;
        this.producer = producer;
        this.copyCheckService = copyCheckService;
        this.ocrService = ocrService;
        this.confirmService = confirmService;
        this.registrationService = registrationService;
        this.damoJsonCodec = damoJsonCodec;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Step 3: validates the session-encrypted image, stores it as received and queues the copy check.
     */
    public IdVerificationSubmitResponse submit(String sessionToken, String userId, IdVerificationSubmitRequest request) {
        ActiveSession session = webSessionService.requireSessionForUser(sessionToken, userId);

        byte[] image = webSessionService.decrypt(session, request.getEncryptedImage());
        if (image.length == 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE_FORMAT, "Decrypted image is empty.");
        }
        if (image.length > properties.getPolicy().getMaxImageSizeBytes()) {
            throw new InvalidRequestException(ErrorCode.IMAGE_SIZE_EXCEEDED,
                    "Image exceeds " + properties.getPolicy().getMaxImageSizeBytes() + " bytes.");
        }

        Instant now = clock.instant();
        String jobId = "IDV-" + UUID.randomUUID();
        IdVerificationRecord record = new IdVerificationRecord();
        record.setJobId(jobId);
        record.setTransactionId(isBlank(request.getTransactionId()) ? jobId : request.getTransactionId());
        record.setUserId(session.getUserId());
        record.setSessionToken(session.getToken());
        record.setIdCardType(request.getIdCardType());
        record.setChannelCode(request.getChannelCode());
        record.setDeviceInfo(request.getDeviceInfo());
        record.setStatus(VerificationStatus.RECEIVED);
        record.setNextAction(NextAction.WAIT);
        record.setVersion(0);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        record.setStatusChangedAt(now);

        if (!isBlank(request.getTransactionId()) && !repository.reserveTransactionId(request.getTransactionId(), jobId)) {
            throw new DuplicateTransactionException(request.getTransactionId());
        }
        repository.saveImage(jobId, request.getEncryptedImage());
        if (!repository.create(record)) {
            throw new IllegalStateException("Job id collision: " + jobId);
        }
        enqueue(record);
        log.info("ID verification accepted jobId={} idCardType={} channel={}",
                jobId, request.getIdCardType(), request.getChannelCode());
        return new IdVerificationSubmitResponse(jobId, VerificationStatus.RECEIVED, now);
    }

    /**
     * Step 6 poll. Never blocks on external calls: OCR and registration reconciliation are started asynchronously.
     */
    public IdVerificationStatusResponse getStatus(String sessionToken, String userId, String jobId) {
        ActiveSession session = webSessionService.requireSessionForUser(sessionToken, userId);
        IdVerificationRecord record = recoverStaleProgress(jobAccessService.loadOwned(jobId, session));

        record = ocrService.triggerIfDue(record).orElse(record);
        registrationService.triggerIfDue(record);

        EncryptedPayload encryptedOcrResult = null;
        if (record.getStatus() == VerificationStatus.OCR_COMPLETED && record.getEncryptedOcrFields() != null) {
            IdentityFields fields = damoJsonCodec.decrypt(record.getEncryptedOcrFields(), IdentityFields.class);
            encryptedOcrResult = webSessionService.encrypt(session, toJson(fields));
        }
        return IdVerificationStatusResponse.from(record, encryptedOcrResult);
    }

    /**
     * Retry is allowed only for OCR_FAILED with RETRY (re-run OCR) or FAILED with a retained image (re-queue copy check).
     */
    public IdVerificationSubmitResponse retry(String sessionToken, String userId, String jobId) {
        ActiveSession session = webSessionService.requireSessionForUser(sessionToken, userId);
        IdVerificationRecord record = jobAccessService.loadOwned(jobId, session);
        boolean hasImage = repository.findImage(jobId).isPresent();

        if (record.getStatus() == VerificationStatus.OCR_FAILED && record.getNextAction() == NextAction.RETRY && hasImage) {
            IdVerificationRecord started = ocrService.retry(record)
                    .orElseThrow(() -> new InvalidVerificationStateException(jobId, record.getStatus().name(), "retry"));
            return new IdVerificationSubmitResponse(jobId, started.getStatus(), clock.instant());
        }
        if (record.getStatus() == VerificationStatus.FAILED && record.getNextAction() == NextAction.RETRY && hasImage) {
            IdVerificationRecord requeued = repository.transition(record, VerificationStatus.RECEIVED, r -> {
                r.setNextAction(NextAction.WAIT);
                r.setReasonCode(null);
                r.setCompletedAt(null);
                r.setCopyCheckVerdict(null);
                r.setCopyCheckRealScore(null);
                r.setSpoofType(null);
                r.setCopyCheckPendingSince(null);
                r.setCopyCheckReconcileAttempts(0);
                r.setCopyCheckResent(false);
            }).orElseThrow(() -> new InvalidVerificationStateException(jobId, record.getStatus().name(), "retry"));
            enqueue(requeued);
            return new IdVerificationSubmitResponse(jobId, requeued.getStatus(), clock.instant());
        }
        throw new InvalidVerificationStateException(jobId, record.getStatus().name(), "retry");
    }

    private void enqueue(IdVerificationRecord received) {
        try {
            producer.publish(properties.getQueue().getStreamKey(), new CopyCheckTask(received.getJobId()),
                    received.getTransactionId());
        } catch (RuntimeException ex) {
            repository.transition(received, VerificationStatus.FAILED, r -> {
                r.setNextAction(NextAction.RETRY);
                r.setReasonCode(ReasonCode.SYSTEM_ERROR);
                r.setCompletedAt(clock.instant());
            });
            throw ex;
        }
    }

    /**
     * A request thread that died mid-call leaves AUTHENTICITY_CHECK_IN_PROGRESS / REGISTRATION_IN_PROGRESS behind.
     * Once stale, the first becomes a retryable check error and the second enters registration reconciliation.
     * A copy check that lost its stream delivery is failed as unresolved.
     */
    private IdVerificationRecord recoverStaleProgress(IdVerificationRecord record) {
        Optional<IdVerificationRecord> abandoned = copyCheckService.expireIfAbandoned(record);
        if (abandoned.isPresent()) {
            return abandoned.get();
        }
        Instant changedAt = record.getStatusChangedAt();
        if (changedAt == null
                || !changedAt.plus(properties.getPolicy().getInProgressStaleAfter()).isBefore(clock.instant())) {
            return record;
        }
        if (record.getStatus() == VerificationStatus.AUTHENTICITY_CHECK_IN_PROGRESS) {
            return confirmService.markCheckError(record).orElse(record);
        }
        if (record.getStatus() == VerificationStatus.REGISTRATION_IN_PROGRESS) {
            return registrationService.markPending(record).orElse(record);
        }
        return record;
    }

    private byte[] toJson(IdentityFields fields) {
        try {
            return objectMapper.writeValueAsBytes(fields);
        } catch (JsonProcessingException ex) {
            throw new CryptoException(ErrorCode.CRYPTO_ENCRYPT_FAILED, "Failed to serialize OCR result.", ex);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
