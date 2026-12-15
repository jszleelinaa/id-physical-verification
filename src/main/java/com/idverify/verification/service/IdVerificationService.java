package com.idverify.verification.service;

import com.idverify.common.crypto.DamoCryptoModule;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.InvalidRequestException;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.exception.VerificationNotFoundException;
import com.idverify.queue.redis.RedisStreamProducer;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import com.idverify.verification.dto.IdVerificationTaskMessage;
import com.idverify.verification.repository.IdVerificationStateRepository;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * AP entry-point service handling ID verification submission, status inquiry, and manual retry.
 */
@Service
public class IdVerificationService {

    private static final Logger log = LoggerFactory.getLogger(IdVerificationService.class);

    private final IdVerificationStateRepository stateRepository;
    private final RedisStreamProducer streamProducer;
    private final DamoCryptoModule damoCryptoModule;
    private final IdVerificationProperties properties;

    public IdVerificationService(
            IdVerificationStateRepository stateRepository,
            RedisStreamProducer streamProducer,
            DamoCryptoModule damoCryptoModule,
            IdVerificationProperties properties) {
        this.stateRepository = stateRepository;
        this.streamProducer = streamProducer;
        this.damoCryptoModule = damoCryptoModule;
        this.properties = properties;
    }

    public IdVerificationSubmitResponse submit(IdVerificationSubmitRequest request) {
        String normalizedBase64 = validateAndNormalizeImageBase64(request.getImageBase64());

        Instant now = Instant.now();
        String verificationId = "IDV-" + UUID.randomUUID().toString().replace("-", "");
        String transactionId = (request.getTransactionId() != null && !request.getTransactionId().isBlank())
                ? request.getTransactionId()
                : verificationId;

        String encryptedImage = damoCryptoModule.encrypt(normalizedBase64);

        IdVerificationRecord record = new IdVerificationRecord();
        record.setVerificationId(verificationId);
        record.setTransactionId(transactionId);
        record.setUserId(request.getUserId());
        record.setRequestedIdCardType(request.getIdCardType());
        record.setChannelCode(request.getChannelCode());
        record.setDeviceInfo(request.getDeviceInfo());
        record.setStatus(VerificationStatus.PENDING);
        record.setRequestedAt(now);
        record.setUpdatedAt(now);

        stateRepository.saveEncryptedImage(verificationId, encryptedImage);
        stateRepository.saveRecord(record);

        IdVerificationTaskMessage taskMessage = new IdVerificationTaskMessage(
                verificationId,
                transactionId,
                request.getUserId(),
                request.getIdCardType(),
                request.getChannelCode(),
                now
        );

        String queuedRecordId = streamProducer.publish(
                properties.getQueue().getStreamKey(),
                taskMessage,
                transactionId
        );

        record.setQueuedRecordId(queuedRecordId);
        record.setUpdatedAt(Instant.now());
        stateRepository.saveRecord(record);

        log.info("Submitted ID physical verification verificationId={} txId={} cardType={} queuedRecordId={}",
                verificationId, transactionId, request.getIdCardType(), queuedRecordId);

        return new IdVerificationSubmitResponse(
                verificationId,
                transactionId,
                record.getStatus(),
                queuedRecordId,
                now
        );
    }

    public IdVerificationStatusResponse getStatus(String verificationId) {
        IdVerificationRecord record = stateRepository.findRecord(verificationId)
                .orElseThrow(() -> new VerificationNotFoundException(verificationId));
        return IdVerificationStatusResponse.from(record);
    }

    public IdVerificationSubmitResponse retry(String verificationId) {
        IdVerificationRecord record = stateRepository.findRecord(verificationId)
                .orElseThrow(() -> new VerificationNotFoundException(verificationId));

        if (record.getStatus() != VerificationStatus.FAILED) {
            throw new InvalidVerificationStateException(
                    "Only FAILED verifications can be retried. Current status: " + record.getStatus());
        }

        if (stateRepository.findEncryptedImage(verificationId).isEmpty()) {
            throw new InvalidVerificationStateException(
                    "Encrypted ID image has expired or been purged; please submit a new verification request.");
        }

        Instant now = Instant.now();
        record.setStatus(VerificationStatus.PENDING);
        record.setRejectReasonCode(null);
        record.setRejectReasonMessage(null);
        record.setCompletedAt(null);
        record.setUpdatedAt(now);

        IdVerificationTaskMessage taskMessage = new IdVerificationTaskMessage(
                record.getVerificationId(),
                record.getTransactionId(),
                record.getUserId(),
                record.getRequestedIdCardType(),
                record.getChannelCode(),
                now
        );

        String queuedRecordId = streamProducer.publish(
                properties.getQueue().getStreamKey(),
                taskMessage,
                record.getTransactionId()
        );

        record.setQueuedRecordId(queuedRecordId);
        stateRepository.saveRecord(record);

        log.info("Re-queued FAILED ID verification verificationId={} queuedRecordId={}",
                verificationId, queuedRecordId);

        return new IdVerificationSubmitResponse(
                record.getVerificationId(),
                record.getTransactionId(),
                record.getStatus(),
                queuedRecordId,
                now
        );
    }

    private String validateAndNormalizeImageBase64(String rawBase64) {
        if (rawBase64 == null || rawBase64.isBlank()) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE_FORMAT, "ID card imageBase64 must not be blank.");
        }

        String normalized = rawBase64.trim();
        int commaIdx = normalized.indexOf(',');
        if (normalized.startsWith("data:") && commaIdx > 0) {
            normalized = normalized.substring(commaIdx + 1).trim();
        }

        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(normalized);
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE_FORMAT, "imageBase64 is not valid Base64.");
        }

        if (decoded.length == 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE_FORMAT, "Decoded ID card image is empty.");
        }

        long maxBytes = properties.getPolicy().getMaxImageSizeBytes();
        if (decoded.length > maxBytes) {
            throw new InvalidRequestException(
                    ErrorCode.IMAGE_SIZE_EXCEEDED,
                    String.format("Image size (%d bytes) exceeds limit (%d bytes).", decoded.length, maxBytes));
        }

        return normalized;
    }
}
