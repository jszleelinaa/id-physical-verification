package com.idverify.verification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.idverify.client.copydetection.CopyDetectionFeignClient;
import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import com.idverify.client.ocr.OcrFeignClient;
import com.idverify.client.ocr.dto.OcrExtractRequest;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import com.idverify.common.crypto.DamoCryptoModule;
import com.idverify.common.crypto.DamoCryptoModuleStub;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ExternalSolutionException;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.RejectReasonCode;
import com.idverify.verification.domain.SpoofType;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.repository.IdVerificationStateRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class IdVerificationProcessorServiceTest {

    private IdVerificationStateRepository stateRepository;
    private OcrFeignClient ocrFeignClient;
    private CopyDetectionFeignClient copyDetectionFeignClient;
    private DamoCryptoModule damoCryptoModule;
    private IdVerificationProperties properties;
    private IdVerificationProcessorService processorService;

    @BeforeEach
    void setUp() {
        stateRepository = mock(IdVerificationStateRepository.class);
        ocrFeignClient = mock(OcrFeignClient.class);
        copyDetectionFeignClient = mock(CopyDetectionFeignClient.class);
        damoCryptoModule = new DamoCryptoModuleStub();
        properties = new IdVerificationProperties();
        processorService = new IdVerificationProcessorService(
                stateRepository,
                ocrFeignClient,
                copyDetectionFeignClient,
                damoCryptoModule,
                properties
        );
    }

    @Test
    void processVerifiesGenuineIdCardEncryptsPiiAndDeletesRawImage() {
        IdVerificationRecord record = pendingRecord("IDV-100", IdCardType.DRIVER_LICENSE);
        when(stateRepository.findRecord("IDV-100")).thenReturn(Optional.of(record));
        when(stateRepository.findEncryptedImage("IDV-100")).thenReturn(Optional.of(damoCryptoModule.encrypt("base64-img")));

        OcrExtractResponse ocrResp = validOcrResponse(IdCardType.DRIVER_LICENSE, 0.96);
        when(ocrFeignClient.extract(any(OcrExtractRequest.class))).thenReturn(ocrResp);

        CopyDetectionResponse copyResp = new CopyDetectionResponse();
        copyResp.setSuccess(true);
        copyResp.setGenuine(true);
        copyResp.setRealScore(0.95);
        copyResp.setSpoofType("NONE");
        when(copyDetectionFeignClient.analyze(any(CopyDetectionRequest.class))).thenReturn(copyResp);

        processorService.process("IDV-100");

        ArgumentCaptor<IdVerificationRecord> captor = ArgumentCaptor.forClass(IdVerificationRecord.class);
        verify(stateRepository, atLeastOnce()).saveRecord(captor.capture());
        IdVerificationRecord finalRecord = captor.getValue();

        assertThat(finalRecord.getStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(finalRecord.getOcrResult().getMaskedRrn()).isEqualTo("900101-1******");
        assertThat(finalRecord.getOcrResult().getEncryptedRrn()).startsWith("DAMO_STUB:");
        assertThat(damoCryptoModule.decrypt(finalRecord.getOcrResult().getEncryptedRrn())).isEqualTo("900101-1234567");
        assertThat(finalRecord.getOcrResult().getMaskedDriverLicenseNumber()).isEqualTo("11-12-******-01");
        assertThat(finalRecord.getCopyDetectionResult().isGenuine()).isTrue();
        assertThat(finalRecord.getCopyDetectionResult().getSpoofType()).isEqualTo(SpoofType.NONE);
        verify(stateRepository).deleteEncryptedImage("IDV-100");
    }

    @Test
    void processRejectsSuspectedCopyAndDeletesRawImage() {
        IdVerificationRecord record = pendingRecord("IDV-101", IdCardType.RESIDENT_REGISTRATION);
        when(stateRepository.findRecord("IDV-101")).thenReturn(Optional.of(record));
        when(stateRepository.findEncryptedImage("IDV-101")).thenReturn(Optional.of(damoCryptoModule.encrypt("base64-img")));
        when(ocrFeignClient.extract(any(OcrExtractRequest.class)))
                .thenReturn(validOcrResponse(IdCardType.RESIDENT_REGISTRATION, 0.92));

        CopyDetectionResponse copyResp = new CopyDetectionResponse();
        copyResp.setSuccess(true);
        copyResp.setGenuine(false);
        copyResp.setRealScore(0.21);
        copyResp.setSpoofType("SCREEN_CAPTURE");
        when(copyDetectionFeignClient.analyze(any(CopyDetectionRequest.class))).thenReturn(copyResp);

        processorService.process("IDV-101");

        assertThat(record.getStatus()).isEqualTo(VerificationStatus.REJECTED);
        assertThat(record.getRejectReasonCode()).isEqualTo(RejectReasonCode.SUSPECTED_COPY_OR_SPOOF);
        assertThat(record.getCopyDetectionResult().getSpoofType()).isEqualTo(SpoofType.SCREEN_CAPTURE);
        verify(stateRepository).deleteEncryptedImage("IDV-101");
    }

    @Test
    void processRejectsWhenOcrConfidenceBelowThresholdWithoutCallingCopyDetection() {
        IdVerificationRecord record = pendingRecord("IDV-102", IdCardType.RESIDENT_REGISTRATION);
        when(stateRepository.findRecord("IDV-102")).thenReturn(Optional.of(record));
        when(stateRepository.findEncryptedImage("IDV-102")).thenReturn(Optional.of(damoCryptoModule.encrypt("base64-img")));
        when(ocrFeignClient.extract(any(OcrExtractRequest.class)))
                .thenReturn(validOcrResponse(IdCardType.RESIDENT_REGISTRATION, 0.45));

        processorService.process("IDV-102");

        assertThat(record.getStatus()).isEqualTo(VerificationStatus.REJECTED);
        assertThat(record.getRejectReasonCode()).isEqualTo(RejectReasonCode.OCR_LOW_CONFIDENCE);
        verify(copyDetectionFeignClient, never()).analyze(any(CopyDetectionRequest.class));
        verify(stateRepository).deleteEncryptedImage("IDV-102");
    }

    @Test
    void processPropagatesRetryableExternalExceptionAndPreservesRawImage() {
        IdVerificationRecord record = pendingRecord("IDV-103", IdCardType.RESIDENT_REGISTRATION);
        when(stateRepository.findRecord("IDV-103")).thenReturn(Optional.of(record));
        when(stateRepository.findEncryptedImage("IDV-103")).thenReturn(Optional.of(damoCryptoModule.encrypt("base64-img")));
        when(ocrFeignClient.extract(any(OcrExtractRequest.class)))
                .thenThrow(new ExternalSolutionException(
                        ErrorCode.OCR_SOLUTION_ERROR, "OCR_SOLUTION", 503, true, "Service unavailable"));

        assertThatThrownBy(() -> processorService.process("IDV-103"))
                .isInstanceOf(ExternalSolutionException.class)
                .matches(ex -> ((ExternalSolutionException) ex).isRetryable());

        verify(stateRepository, never()).deleteEncryptedImage("IDV-103");
    }

    @Test
    void markFailedUpdatesStatusToFailedAndDeletesRawImage() {
        IdVerificationRecord record = pendingRecord("IDV-104", IdCardType.RESIDENT_REGISTRATION);
        when(stateRepository.findRecord("IDV-104")).thenReturn(Optional.of(record));

        processorService.markFailed("IDV-104", new RuntimeException("Exhausted retries"));

        assertThat(record.getStatus()).isEqualTo(VerificationStatus.FAILED);
        assertThat(record.getRejectReasonCode()).isEqualTo(RejectReasonCode.SYSTEM_PROCESSING_ERROR);
        verify(stateRepository).deleteEncryptedImage("IDV-104");
    }

    private IdVerificationRecord pendingRecord(String id, IdCardType type) {
        IdVerificationRecord record = new IdVerificationRecord();
        record.setVerificationId(id);
        record.setTransactionId("TX-" + id);
        record.setUserId("USER-1");
        record.setRequestedIdCardType(type);
        record.setChannelCode("MOBILE_APP");
        record.setStatus(VerificationStatus.PENDING);
        return record;
    }

    private OcrExtractResponse validOcrResponse(IdCardType type, double confidence) {
        OcrExtractResponse resp = new OcrExtractResponse();
        resp.setSuccess(true);
        resp.setDetectedIdCardType(type.name());
        resp.setName("홍길동");
        resp.setResidentRegistrationNumber("900101-1234567");
        resp.setIssueDate("20220115");
        if (type == IdCardType.DRIVER_LICENSE) {
            resp.setDriverLicenseNumber("11-12-123456-01");
        }
        resp.setMaskedImageBase64("masked-img-base64");
        resp.setConfidenceScore(confidence);
        return resp;
    }
}
