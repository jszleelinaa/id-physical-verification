package com.idverify.verification.dto;

import com.idverify.verification.domain.CopyDetectionResult;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.OcrResult;
import com.idverify.verification.domain.RejectReasonCode;
import com.idverify.verification.domain.SpoofType;
import com.idverify.verification.domain.VerificationStatus;
import java.time.Instant;

public class IdVerificationStatusResponse {

    private final String verificationId;
    private final String transactionId;
    private final String userId;
    private final IdCardType requestedIdCardType;
    private final VerificationStatus status;
    private final OcrSummary ocr;
    private final CopyDetectionSummary copyDetection;
    private final RejectReasonCode rejectReasonCode;
    private final String rejectReasonMessage;
    private final Instant requestedAt;
    private final Instant updatedAt;
    private final Instant completedAt;

    public IdVerificationStatusResponse(
            String verificationId,
            String transactionId,
            String userId,
            IdCardType requestedIdCardType,
            VerificationStatus status,
            OcrSummary ocr,
            CopyDetectionSummary copyDetection,
            RejectReasonCode rejectReasonCode,
            String rejectReasonMessage,
            Instant requestedAt,
            Instant updatedAt,
            Instant completedAt) {
        this.verificationId = verificationId;
        this.transactionId = transactionId;
        this.userId = userId;
        this.requestedIdCardType = requestedIdCardType;
        this.status = status;
        this.ocr = ocr;
        this.copyDetection = copyDetection;
        this.rejectReasonCode = rejectReasonCode;
        this.rejectReasonMessage = rejectReasonMessage;
        this.requestedAt = requestedAt;
        this.updatedAt = updatedAt;
        this.completedAt = completedAt;
    }

    public static IdVerificationStatusResponse from(IdVerificationRecord record) {
        OcrSummary ocrSummary = null;
        OcrResult ocr = record.getOcrResult();
        if (ocr != null) {
            ocrSummary = new OcrSummary(
                    ocr.getDetectedIdCardType(),
                    ocr.getName(),
                    ocr.getMaskedRrn(),
                    ocr.getIssueDate(),
                    ocr.getMaskedDriverLicenseNumber(),
                    ocr.getConfidenceScore()
            );
        }

        CopyDetectionSummary copySummary = null;
        CopyDetectionResult copy = record.getCopyDetectionResult();
        if (copy != null) {
            copySummary = new CopyDetectionSummary(
                    copy.isGenuine(),
                    copy.getRealScore(),
                    copy.getSpoofType()
            );
        }

        return new IdVerificationStatusResponse(
                record.getVerificationId(),
                record.getTransactionId(),
                record.getUserId(),
                record.getRequestedIdCardType(),
                record.getStatus(),
                ocrSummary,
                copySummary,
                record.getRejectReasonCode(),
                record.getRejectReasonMessage(),
                record.getRequestedAt(),
                record.getUpdatedAt(),
                record.getCompletedAt()
        );
    }

    public String getVerificationId() {
        return verificationId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public String getUserId() {
        return userId;
    }

    public IdCardType getRequestedIdCardType() {
        return requestedIdCardType;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public OcrSummary getOcr() {
        return ocr;
    }

    public CopyDetectionSummary getCopyDetection() {
        return copyDetection;
    }

    public RejectReasonCode getRejectReasonCode() {
        return rejectReasonCode;
    }

    public String getRejectReasonMessage() {
        return rejectReasonMessage;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public static class OcrSummary {
        private final String detectedIdCardType;
        private final String name;
        private final String maskedRrn;
        private final String issueDate;
        private final String maskedDriverLicenseNumber;
        private final double confidenceScore;

        public OcrSummary(
                String detectedIdCardType,
                String name,
                String maskedRrn,
                String issueDate,
                String maskedDriverLicenseNumber,
                double confidenceScore) {
            this.detectedIdCardType = detectedIdCardType;
            this.name = name;
            this.maskedRrn = maskedRrn;
            this.issueDate = issueDate;
            this.maskedDriverLicenseNumber = maskedDriverLicenseNumber;
            this.confidenceScore = confidenceScore;
        }

        public String getDetectedIdCardType() {
            return detectedIdCardType;
        }

        public String getName() {
            return name;
        }

        public String getMaskedRrn() {
            return maskedRrn;
        }

        public String getIssueDate() {
            return issueDate;
        }

        public String getMaskedDriverLicenseNumber() {
            return maskedDriverLicenseNumber;
        }

        public double getConfidenceScore() {
            return confidenceScore;
        }
    }

    public static class CopyDetectionSummary {
        private final boolean genuine;
        private final double realScore;
        private final SpoofType spoofType;

        public CopyDetectionSummary(boolean genuine, double realScore, SpoofType spoofType) {
            this.genuine = genuine;
            this.realScore = realScore;
            this.spoofType = spoofType;
        }

        public boolean isGenuine() {
            return genuine;
        }

        public double getRealScore() {
            return realScore;
        }

        public SpoofType getSpoofType() {
            return spoofType;
        }
    }
}
