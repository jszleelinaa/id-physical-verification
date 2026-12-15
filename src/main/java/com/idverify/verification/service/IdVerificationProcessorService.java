package com.idverify.verification.service;

import com.idverify.client.copydetection.CopyDetectionFeignClient;
import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import com.idverify.client.ocr.OcrFeignClient;
import com.idverify.client.ocr.dto.OcrExtractRequest;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import com.idverify.common.crypto.DamoCryptoModule;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ExternalSolutionException;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.CopyDetectionResult;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.OcrResult;
import com.idverify.verification.domain.RejectReasonCode;
import com.idverify.verification.domain.SpoofType;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.repository.IdVerificationStateRepository;
import feign.FeignException;
import feign.RetryableException;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Worker-side orchestration service executing the physical ID verification pipeline:
 * 1) Load state & decrypt temporary image (D'Amo)
 * 2) Call OCR solution via OpenFeign, validate fields & encrypt extracted PII (D'Amo)
 * 3) Call Copy-Detection solution via OpenFeign, verify physical authenticity
 * 4) Finalize verdict (VERIFIED / REJECTED) & purge raw encrypted image
 */
@Service
public class IdVerificationProcessorService {

    private static final Logger log = LoggerFactory.getLogger(IdVerificationProcessorService.class);

    private final IdVerificationStateRepository stateRepository;
    private final OcrFeignClient ocrFeignClient;
    private final CopyDetectionFeignClient copyDetectionFeignClient;
    private final DamoCryptoModule damoCryptoModule;
    private final IdVerificationProperties properties;

    public IdVerificationProcessorService(
            IdVerificationStateRepository stateRepository,
            OcrFeignClient ocrFeignClient,
            CopyDetectionFeignClient copyDetectionFeignClient,
            DamoCryptoModule damoCryptoModule,
            IdVerificationProperties properties) {
        this.stateRepository = stateRepository;
        this.ocrFeignClient = ocrFeignClient;
        this.copyDetectionFeignClient = copyDetectionFeignClient;
        this.damoCryptoModule = damoCryptoModule;
        this.properties = properties;
    }

    public void process(String verificationId) {
        Optional<IdVerificationRecord> maybeRecord = stateRepository.findRecord(verificationId);
        if (maybeRecord.isEmpty()) {
            log.warn("Skipping processing: verification record not found or expired verificationId={}", verificationId);
            return;
        }

        IdVerificationRecord record = maybeRecord.get();
        if (record.getStatus() == VerificationStatus.VERIFIED || record.getStatus() == VerificationStatus.REJECTED) {
            log.info("Skipping already finalized verificationId={} status={}", verificationId, record.getStatus());
            return;
        }

        record.setStatus(VerificationStatus.PROCESSING);
        record.setUpdatedAt(Instant.now());
        stateRepository.saveRecord(record);

        Optional<String> encryptedImage = stateRepository.findEncryptedImage(verificationId);
        if (encryptedImage.isEmpty()) {
            rejectAndCleanup(record, RejectReasonCode.IMAGE_EXPIRED, RejectReasonCode.IMAGE_EXPIRED.getDefaultMessage());
            return;
        }

        String plainImageBase64 = damoCryptoModule.decrypt(encryptedImage.get());

        // Step 1: Call OCR Solution via FeignClient
        OcrExtractResponse ocrResponse = callOcrSolution(record, plainImageBase64);
        if (!validateAndAttachOcrResult(record, ocrResponse)) {
            return;
        }

        // Step 2: Call Copy-Detection (Anti-Spoofing) Solution via FeignClient
        CopyDetectionResponse copyResponse = callCopyDetectionSolution(record, plainImageBase64);
        if (!validateAndAttachCopyDetectionResult(record, copyResponse)) {
            return;
        }

        // Step 3: Finalize as VERIFIED and purge raw image
        Instant now = Instant.now();
        record.setStatus(VerificationStatus.VERIFIED);
        record.setUpdatedAt(now);
        record.setCompletedAt(now);
        stateRepository.saveRecord(record);
        stateRepository.deleteEncryptedImage(verificationId);

        log.info("ID physical verification VERIFIED verificationId={} cardType={} ocrConfidence={} realScore={}",
                verificationId,
                record.getRequestedIdCardType(),
                record.getOcrResult().getConfidenceScore(),
                record.getCopyDetectionResult().getRealScore());
    }

    public void markFailed(String verificationId, Throwable cause) {
        stateRepository.findRecord(verificationId).ifPresent(record -> {
            if (record.getStatus() == VerificationStatus.VERIFIED || record.getStatus() == VerificationStatus.REJECTED) {
                return;
            }
            Instant now = Instant.now();
            record.setStatus(VerificationStatus.FAILED);
            record.setRejectReasonCode(RejectReasonCode.SYSTEM_PROCESSING_ERROR);
            record.setRejectReasonMessage(cause != null && cause.getMessage() != null
                    ? cause.getMessage()
                    : RejectReasonCode.SYSTEM_PROCESSING_ERROR.getDefaultMessage());
            record.setUpdatedAt(now);
            record.setCompletedAt(now);
            stateRepository.saveRecord(record);
            stateRepository.deleteEncryptedImage(verificationId);
            log.error("Marked verificationId={} as FAILED after terminal processing error.", verificationId, cause);
        });
    }

    private OcrExtractResponse callOcrSolution(IdVerificationRecord record, String plainImageBase64) {
        OcrExtractRequest request = new OcrExtractRequest(
                record.getTransactionId(),
                record.getRequestedIdCardType().name(),
                plainImageBase64,
                true
        );
        try {
            OcrExtractResponse response = ocrFeignClient.extract(request);
            if (response == null) {
                throw new ExternalSolutionException(
                        ErrorCode.OCR_SOLUTION_ERROR,
                        "OCR_SOLUTION",
                        502,
                        true,
                        "OCR solution returned an empty response.");
            }
            return response;
        } catch (ExternalSolutionException ex) {
            throw ex;
        } catch (RetryableException ex) {
            throw new ExternalSolutionException(
                    ErrorCode.EXTERNAL_SOLUTION_TIMEOUT,
                    "OCR_SOLUTION",
                    504,
                    true,
                    "OCR solution request timed out or network error occurred.",
                    ex);
        } catch (FeignException ex) {
            boolean retryable = ex.status() <= 0 || ex.status() >= 500 || ex.status() == 408 || ex.status() == 429;
            throw new ExternalSolutionException(
                    ErrorCode.OCR_SOLUTION_ERROR,
                    "OCR_SOLUTION",
                    ex.status(),
                    retryable,
                    "OCR solution Feign invocation failed: " + ex.getMessage(),
                    ex);
        }
    }

    private boolean validateAndAttachOcrResult(IdVerificationRecord record, OcrExtractResponse response) {
        if (!response.isSuccess()) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.OCR_EXTRACTION_FAILED,
                    response.getResultMessage() != null
                            ? response.getResultMessage()
                            : RejectReasonCode.OCR_EXTRACTION_FAILED.getDefaultMessage());
            return false;
        }

        double minConfidence = properties.getPolicy().getMinOcrConfidence();
        if (response.getConfidenceScore() < minConfidence) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.OCR_LOW_CONFIDENCE,
                    String.format("OCR confidence %.2f is below minimum threshold %.2f.",
                            response.getConfidenceScore(), minConfidence));
            return false;
        }

        if (properties.getPolicy().isRequireIdTypeMatch()
                && response.getDetectedIdCardType() != null
                && !record.getRequestedIdCardType().name().equalsIgnoreCase(response.getDetectedIdCardType().trim())) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.ID_CARD_TYPE_MISMATCH,
                    String.format("Requested %s but OCR detected %s.",
                            record.getRequestedIdCardType(), response.getDetectedIdCardType()));
            return false;
        }

        if (isBlank(response.getName()) || isBlank(response.getResidentRegistrationNumber()) || isBlank(response.getIssueDate())) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.OCR_REQUIRED_FIELD_MISSING,
                    "Mandatory OCR fields (name, RRN, issueDate) are incomplete.");
            return false;
        }

        if (record.getRequestedIdCardType() == IdCardType.DRIVER_LICENSE && isBlank(response.getDriverLicenseNumber())) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.OCR_REQUIRED_FIELD_MISSING,
                    "Driver license number is required for DRIVER_LICENSE verification.");
            return false;
        }

        OcrResult ocrResult = new OcrResult();
        ocrResult.setDetectedIdCardType(response.getDetectedIdCardType());
        ocrResult.setName(response.getName());
        ocrResult.setEncryptedRrn(damoCryptoModule.encrypt(response.getResidentRegistrationNumber()));
        ocrResult.setMaskedRrn(PiiMaskingUtil.maskRrn(response.getResidentRegistrationNumber()));
        ocrResult.setIssueDate(response.getIssueDate());
        if (!isBlank(response.getDriverLicenseNumber())) {
            ocrResult.setEncryptedDriverLicenseNumber(damoCryptoModule.encrypt(response.getDriverLicenseNumber()));
            ocrResult.setMaskedDriverLicenseNumber(PiiMaskingUtil.maskDriverLicenseNumber(response.getDriverLicenseNumber()));
        }
        if (!isBlank(response.getMaskedImageBase64())) {
            ocrResult.setEncryptedMaskedImage(damoCryptoModule.encrypt(response.getMaskedImageBase64()));
        }
        ocrResult.setConfidenceScore(response.getConfidenceScore());

        record.setOcrResult(ocrResult);
        record.setStatus(VerificationStatus.OCR_COMPLETED);
        record.setUpdatedAt(Instant.now());
        stateRepository.saveRecord(record);
        return true;
    }

    private CopyDetectionResponse callCopyDetectionSolution(IdVerificationRecord record, String plainImageBase64) {
        CopyDetectionRequest request = new CopyDetectionRequest(
                record.getTransactionId(),
                record.getRequestedIdCardType().name(),
                plainImageBase64,
                record.getDeviceInfo()
        );
        try {
            CopyDetectionResponse response = copyDetectionFeignClient.analyze(request);
            if (response == null) {
                throw new ExternalSolutionException(
                        ErrorCode.COPY_DETECTION_SOLUTION_ERROR,
                        "COPY_DETECTION_SOLUTION",
                        502,
                        true,
                        "Copy detection solution returned an empty response.");
            }
            return response;
        } catch (ExternalSolutionException ex) {
            throw ex;
        } catch (RetryableException ex) {
            throw new ExternalSolutionException(
                    ErrorCode.EXTERNAL_SOLUTION_TIMEOUT,
                    "COPY_DETECTION_SOLUTION",
                    504,
                    true,
                    "Copy detection solution request timed out or network error occurred.",
                    ex);
        } catch (FeignException ex) {
            boolean retryable = ex.status() <= 0 || ex.status() >= 500 || ex.status() == 408 || ex.status() == 429;
            throw new ExternalSolutionException(
                    ErrorCode.COPY_DETECTION_SOLUTION_ERROR,
                    "COPY_DETECTION_SOLUTION",
                    ex.status(),
                    retryable,
                    "Copy detection solution Feign invocation failed: " + ex.getMessage(),
                    ex);
        }
    }

    private boolean validateAndAttachCopyDetectionResult(IdVerificationRecord record, CopyDetectionResponse response) {
        CopyDetectionResult result = new CopyDetectionResult();
        result.setGenuine(response.isGenuine());
        result.setRealScore(response.getRealScore());
        result.setSpoofType(SpoofType.fromRaw(response.getSpoofType()));
        result.setSolutionResultCode(response.getResultCode());
        result.setSolutionResultMessage(response.getResultMessage());

        record.setCopyDetectionResult(result);

        if (!response.isSuccess()) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.COPY_DETECTION_FAILED,
                    response.getResultMessage() != null
                            ? response.getResultMessage()
                            : RejectReasonCode.COPY_DETECTION_FAILED.getDefaultMessage());
            return false;
        }

        if (!response.isGenuine()) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.SUSPECTED_COPY_OR_SPOOF,
                    String.format("ID card detected as non-genuine (spoofType=%s, realScore=%.2f).",
                            result.getSpoofType(), result.getRealScore()));
            return false;
        }

        double minRealScore = properties.getPolicy().getMinRealScore();
        if (response.getRealScore() < minRealScore) {
            rejectAndCleanup(
                    record,
                    RejectReasonCode.REAL_SCORE_BELOW_THRESHOLD,
                    String.format("Real score %.2f is below minimum threshold %.2f.",
                            response.getRealScore(), minRealScore));
            return false;
        }

        record.setStatus(VerificationStatus.COPY_CHECK_COMPLETED);
        record.setUpdatedAt(Instant.now());
        stateRepository.saveRecord(record);
        return true;
    }

    private void rejectAndCleanup(IdVerificationRecord record, RejectReasonCode reasonCode, String reasonMessage) {
        Instant now = Instant.now();
        record.setStatus(VerificationStatus.REJECTED);
        record.setRejectReasonCode(reasonCode);
        record.setRejectReasonMessage(reasonMessage);
        record.setUpdatedAt(now);
        record.setCompletedAt(now);
        stateRepository.saveRecord(record);
        stateRepository.deleteEncryptedImage(record.getVerificationId());

        log.info("ID physical verification REJECTED verificationId={} reasonCode={} reason={}",
                record.getVerificationId(), reasonCode, reasonMessage);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
