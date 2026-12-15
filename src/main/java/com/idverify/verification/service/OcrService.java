package com.idverify.verification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.client.common.ExternalCallOutcome;
import com.idverify.client.ocr.OcrFeignClient;
import com.idverify.client.ocr.OcrMessageCipher;
import com.idverify.client.ocr.dto.OcrExtractRequest;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import com.idverify.client.ocr.dto.OcrRequestPayload;
import com.idverify.client.ocr.dto.OcrResultPayload;
import com.idverify.common.crypto.DamoJsonCodec;
import com.idverify.session.ActiveSession;
import com.idverify.session.EncryptedPayload;
import com.idverify.session.WebSessionService;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.config.VerificationAsyncConfig;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.IdentityFields;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.repository.IdVerificationStateRepository;
import com.idverify.verification.repository.JobLockManager;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * AP-side OCR. Triggered by a status poll that observes {@code COPY_CHECK_PASSED} (or a stale
 * {@code OCR_IN_PROGRESS}) and by an explicit retry; runs on a bounded executor so the poll never blocks.
 */
@Service
public class OcrService {

    private static final Logger log = LoggerFactory.getLogger(OcrService.class);
    static final String LOCK_PURPOSE = "ocr";

    private final IdVerificationStateRepository repository;
    private final JobLockManager lockManager;
    private final WebSessionService webSessionService;
    private final OcrFeignClient ocrClient;
    private final OcrMessageCipher ocrMessageCipher;
    private final DamoJsonCodec damoJsonCodec;
    private final ObjectMapper objectMapper;
    private final IdVerificationProperties properties;
    private final Executor executor;
    private final Clock clock;

    public OcrService(
            IdVerificationStateRepository repository,
            JobLockManager lockManager,
            WebSessionService webSessionService,
            OcrFeignClient ocrClient,
            OcrMessageCipher ocrMessageCipher,
            DamoJsonCodec damoJsonCodec,
            ObjectMapper objectMapper,
            IdVerificationProperties properties,
            @Qualifier(VerificationAsyncConfig.EXECUTOR_BEAN) Executor executor,
            Clock clock) {
        this.repository = repository;
        this.lockManager = lockManager;
        this.webSessionService = webSessionService;
        this.ocrClient = ocrClient;
        this.ocrMessageCipher = ocrMessageCipher;
        this.damoJsonCodec = damoJsonCodec;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.executor = executor;
        this.clock = clock;
    }

    /**
     * Starts OCR when the polled record is ready for it. Never blocks on the OCR call.
     *
     * @return the record after the claim, or empty when nothing was started
     */
    public Optional<IdVerificationRecord> triggerIfDue(IdVerificationRecord record) {
        if (record.getStatus() == VerificationStatus.COPY_CHECK_PASSED || isStaleInProgress(record)) {
            return start(record);
        }
        return Optional.empty();
    }

    /**
     * Re-runs OCR for {@code OCR_FAILED} with next action {@code RETRY}.
     */
    public Optional<IdVerificationRecord> retry(IdVerificationRecord record) {
        if (record.getStatus() != VerificationStatus.OCR_FAILED || record.getNextAction() != NextAction.RETRY) {
            return Optional.empty();
        }
        return start(record);
    }

    private boolean isStaleInProgress(IdVerificationRecord record) {
        if (record.getStatus() != VerificationStatus.OCR_IN_PROGRESS || record.getStatusChangedAt() == null) {
            return false;
        }
        Duration lockTtl = properties.getLock().getOcrTtl();
        return record.getStatusChangedAt().plus(lockTtl).isBefore(clock.instant());
    }

    private Optional<IdVerificationRecord> start(IdVerificationRecord record) {
        String jobId = record.getJobId();
        Optional<String> owner = lockManager.tryAcquire(LOCK_PURPOSE, jobId, properties.getLock().getOcrTtl());
        if (owner.isEmpty()) {
            return Optional.empty();
        }
        Optional<IdVerificationRecord> claimed;
        try {
            claimed = repository.transition(record, VerificationStatus.OCR_IN_PROGRESS, r -> {
                r.setNextAction(NextAction.WAIT);
                r.setReasonCode(null);
                r.setOcrAttempts(r.getOcrAttempts() + 1);
            });
        } catch (RuntimeException ex) {
            lockManager.release(LOCK_PURPOSE, jobId, owner.get());
            throw ex;
        }
        if (claimed.isEmpty()) {
            lockManager.release(LOCK_PURPOSE, jobId, owner.get());
            return Optional.empty();
        }
        IdVerificationRecord inProgress = claimed.get();
        try {
            executor.execute(() -> runAndRelease(inProgress, owner.get()));
        } catch (RejectedExecutionException ex) {
            // The job stays OCR_IN_PROGRESS and is re-triggered by a later poll once it is stale.
            lockManager.release(LOCK_PURPOSE, jobId, owner.get());
            log.warn("OCR executor saturated; deferring jobId={}", jobId);
        }
        return claimed;
    }

    private void runAndRelease(IdVerificationRecord inProgress, String owner) {
        try {
            Optional<IdVerificationRecord> latest = repository.find(inProgress.getJobId());
            if (latest.isEmpty() || latest.get().getVersion() != inProgress.getVersion()) {
                // Queued past the lock TTL and re-claimed (or finished) by another run.
                log.info("Skipping superseded OCR run jobId={}", inProgress.getJobId());
                return;
            }
            run(inProgress);
        } catch (Exception ex) {
            log.error("OCR processing crashed jobId={}", inProgress.getJobId(), ex);
            failOcr(inProgress, NextAction.RETRY, ReasonCode.OCR_COMMUNICATION_ERROR);
        } finally {
            lockManager.release(LOCK_PURPOSE, inProgress.getJobId(), owner);
        }
    }

    void run(IdVerificationRecord current) {
        Optional<ActiveSession> session = webSessionService.findSession(current.getSessionToken());
        if (session.isEmpty()) {
            terminate(current, ReasonCode.SESSION_EXPIRED);
            return;
        }
        Optional<EncryptedPayload> image = repository.findImage(current.getJobId());
        if (image.isEmpty()) {
            failOcr(current, NextAction.RETAKE, ReasonCode.IMAGE_EXPIRED);
            return;
        }

        byte[] imageBytes;
        try {
            imageBytes = webSessionService.decrypt(session.get(), image.get());
        } catch (RuntimeException ex) {
            log.error("Stored image could not be decrypted jobId={}", current.getJobId());
            terminate(current, ReasonCode.SYSTEM_ERROR);
            return;
        }

        OcrExtractResponse response;
        try {
            String encryptedRequest = ocrMessageCipher.encrypt(objectMapper.writeValueAsString(
                    new OcrRequestPayload(Base64.getEncoder().encodeToString(imageBytes))));
            response = ocrClient.extract(new OcrExtractRequest(
                    current.getTransactionId(), current.getIdCardType().name(), encryptedRequest));
        } catch (Exception ex) {
            boolean rejected = ExternalCallOutcome.classify(ex) == ExternalCallOutcome.REJECTED;
            log.warn("OCR call failed jobId={} rejected={}: {}", current.getJobId(), rejected, ex.getMessage());
            failOcr(current, rejected ? NextAction.RETAKE : NextAction.RETRY,
                    rejected ? ReasonCode.OCR_REQUEST_REJECTED : ReasonCode.OCR_COMMUNICATION_ERROR);
            return;
        }
        if (response == null) {
            failOcr(current, NextAction.RETRY, ReasonCode.OCR_COMMUNICATION_ERROR);
            return;
        }
        if (!response.isSuccess()) {
            log.info("OCR extraction failed jobId={} resultCode={}", current.getJobId(), response.getResultCode());
            failOcr(current, NextAction.RETAKE, ReasonCode.OCR_EXTRACTION_FAILED);
            return;
        }

        OcrResultPayload result;
        try {
            result = objectMapper.readValue(ocrMessageCipher.decrypt(response.getEncryptedPayload()), OcrResultPayload.class);
        } catch (Exception ex) {
            log.warn("OCR response could not be decrypted jobId={}", current.getJobId());
            failOcr(current, NextAction.RETRY, ReasonCode.OCR_COMMUNICATION_ERROR);
            return;
        }

        ReasonCode rejection = validate(current.getIdCardType(), result);
        if (rejection != null) {
            log.info("OCR result rejected jobId={} reason={}", current.getJobId(), rejection);
            failOcr(current, NextAction.RETAKE, rejection);
            return;
        }

        IdentityFields fields = new IdentityFields(result.getName(), result.getResidentRegistrationNumber(),
                result.getIssueDate(), result.getDriverLicenseNumber());
        String encryptedFields = damoJsonCodec.encrypt(fields);
        Optional<IdVerificationRecord> completed = repository.transition(current, VerificationStatus.OCR_COMPLETED, r -> {
            r.setNextAction(NextAction.CONFIRM_INPUT);
            r.setReasonCode(null);
            r.setEncryptedOcrFields(encryptedFields);
        });
        if (completed.isPresent()) {
            repository.deleteImage(current.getJobId());
            log.info("OCR completed jobId={} confidence={}", current.getJobId(), result.getConfidenceScore());
        }
    }

    private ReasonCode validate(IdCardType expectedType, OcrResultPayload result) {
        Double confidence = result.getConfidenceScore();
        if (confidence == null || confidence < properties.getPolicy().getMinOcrConfidence()) {
            return ReasonCode.OCR_LOW_CONFIDENCE;
        }
        if (properties.getPolicy().isRequireIdTypeMatch()
                && !expectedType.name().equalsIgnoreCase(String.valueOf(result.getDetectedIdCardType()))) {
            return ReasonCode.ID_CARD_TYPE_MISMATCH;
        }
        if (isBlank(result.getName()) || isBlank(result.getResidentRegistrationNumber()) || isBlank(result.getIssueDate())) {
            return ReasonCode.OCR_REQUIRED_FIELD_MISSING;
        }
        if (expectedType == IdCardType.DRIVER_LICENSE && isBlank(result.getDriverLicenseNumber())) {
            return ReasonCode.OCR_REQUIRED_FIELD_MISSING;
        }
        return null;
    }

    private void failOcr(IdVerificationRecord current, NextAction nextAction, ReasonCode reason) {
        Optional<IdVerificationRecord> failed = repository.transition(current, VerificationStatus.OCR_FAILED, r -> {
            r.setNextAction(nextAction);
            r.setReasonCode(reason);
        });
        if (failed.isPresent() && nextAction == NextAction.RETAKE) {
            repository.deleteImage(current.getJobId());
        }
    }

    private void terminate(IdVerificationRecord current, ReasonCode reason) {
        Optional<IdVerificationRecord> failed = repository.transition(current, VerificationStatus.FAILED, r -> {
            r.setNextAction(NextAction.NONE);
            r.setReasonCode(reason);
            r.setCompletedAt(clock.instant());
        });
        if (failed.isPresent()) {
            repository.deleteImage(current.getJobId());
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
