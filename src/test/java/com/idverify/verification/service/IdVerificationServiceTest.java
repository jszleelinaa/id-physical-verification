package com.idverify.verification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.idverify.common.crypto.DamoCryptoModule;
import com.idverify.common.crypto.DamoCryptoModuleStub;
import com.idverify.exception.InvalidRequestException;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.exception.VerificationNotFoundException;
import com.idverify.queue.redis.RedisStreamProducer;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import com.idverify.verification.dto.IdVerificationTaskMessage;
import com.idverify.verification.repository.IdVerificationStateRepository;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class IdVerificationServiceTest {

    private IdVerificationStateRepository stateRepository;
    private RedisStreamProducer streamProducer;
    private DamoCryptoModule damoCryptoModule;
    private IdVerificationProperties properties;
    private IdVerificationService service;

    @BeforeEach
    void setUp() {
        stateRepository = mock(IdVerificationStateRepository.class);
        streamProducer = mock(RedisStreamProducer.class);
        damoCryptoModule = new DamoCryptoModuleStub();
        properties = new IdVerificationProperties();
        service = new IdVerificationService(stateRepository, streamProducer, damoCryptoModule, properties);
    }

    @Test
    void submitEncryptsImageStoresStateAndPublishesToStream() {
        String sampleBase64 = Base64.getEncoder().encodeToString("fake-jpeg-bytes".getBytes(StandardCharsets.UTF_8));
        IdVerificationSubmitRequest request = new IdVerificationSubmitRequest();
        request.setTransactionId("TX-1001");
        request.setUserId("USER-01");
        request.setIdCardType(IdCardType.RESIDENT_REGISTRATION);
        request.setImageBase64("data:image/jpeg;base64," + sampleBase64);
        request.setChannelCode("MOBILE_APP");

        when(streamProducer.publish(eq(properties.getQueue().getStreamKey()), any(IdVerificationTaskMessage.class), eq("TX-1001")))
                .thenReturn("1700000000100-0");

        IdVerificationSubmitResponse response = service.submit(request);

        assertThat(response.getVerificationId()).startsWith("IDV-");
        assertThat(response.getTransactionId()).isEqualTo("TX-1001");
        assertThat(response.getStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(response.getQueuedRecordId()).isEqualTo("1700000000100-0");

        ArgumentCaptor<String> encryptedCaptor = ArgumentCaptor.forClass(String.class);
        verify(stateRepository).saveEncryptedImage(eq(response.getVerificationId()), encryptedCaptor.capture());
        assertThat(encryptedCaptor.getValue()).startsWith("DAMO_STUB:");
        assertThat(damoCryptoModule.decrypt(encryptedCaptor.getValue())).isEqualTo(sampleBase64);

        verify(stateRepository, atLeastOnce()).saveRecord(any(IdVerificationRecord.class));
    }

    @Test
    void submitRejectsInvalidBase64Image() {
        IdVerificationSubmitRequest request = new IdVerificationSubmitRequest();
        request.setUserId("USER-01");
        request.setIdCardType(IdCardType.RESIDENT_REGISTRATION);
        request.setImageBase64("!!!not-base64!!!");
        request.setChannelCode("MOBILE_APP");

        assertThatThrownBy(() -> service.submit(request))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void getStatusThrowsNotFoundWhenMissing() {
        when(stateRepository.findRecord("IDV-MISSING")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStatus("IDV-MISSING"))
                .isInstanceOf(VerificationNotFoundException.class);
    }

    @Test
    void retryReQueuesFailedRecordWhenEncryptedImageExists() {
        IdVerificationRecord failedRecord = new IdVerificationRecord();
        failedRecord.setVerificationId("IDV-FAIL-1");
        failedRecord.setTransactionId("TX-FAIL-1");
        failedRecord.setUserId("USER-01");
        failedRecord.setRequestedIdCardType(IdCardType.DRIVER_LICENSE);
        failedRecord.setChannelCode("MOBILE_APP");
        failedRecord.setStatus(VerificationStatus.FAILED);

        when(stateRepository.findRecord("IDV-FAIL-1")).thenReturn(Optional.of(failedRecord));
        when(stateRepository.findEncryptedImage("IDV-FAIL-1")).thenReturn(Optional.of("DAMO_STUB:abc"));
        when(streamProducer.publish(anyString(), any(IdVerificationTaskMessage.class), eq("TX-FAIL-1")))
                .thenReturn("1700000000200-0");

        IdVerificationSubmitResponse response = service.retry("IDV-FAIL-1");

        assertThat(response.getStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(response.getQueuedRecordId()).isEqualTo("1700000000200-0");
    }

    @Test
    void retryThrowsConflictWhenStatusIsNotFailed() {
        IdVerificationRecord verified = new IdVerificationRecord();
        verified.setVerificationId("IDV-OK");
        verified.setStatus(VerificationStatus.VERIFIED);

        when(stateRepository.findRecord("IDV-OK")).thenReturn(Optional.of(verified));

        assertThatThrownBy(() -> service.retry("IDV-OK"))
                .isInstanceOf(InvalidVerificationStateException.class);
    }

    @Test
    void getStatusReturnsMappedStatusResponse() {
        IdVerificationRecord record = new IdVerificationRecord();
        record.setVerificationId("IDV-1");
        record.setTransactionId("TX-1");
        record.setUserId("USER-1");
        record.setRequestedIdCardType(IdCardType.RESIDENT_REGISTRATION);
        record.setStatus(VerificationStatus.VERIFIED);
        when(stateRepository.findRecord("IDV-1")).thenReturn(Optional.of(record));

        IdVerificationStatusResponse response = service.getStatus("IDV-1");

        assertThat(response.getVerificationId()).isEqualTo("IDV-1");
        assertThat(response.getStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }
}
