package com.idverify.verification.service;

import static com.idverify.support.VerificationFixture.copyResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.idverify.client.core.dto.AuthenticityCheckResultPayload;
import com.idverify.client.core.dto.CoreEncryptedRequest;
import com.idverify.client.core.dto.CoreEncryptedResponse;
import com.idverify.client.core.dto.RegistrationResultPayload;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ErrorResponse;
import com.idverify.exception.ExternalSolutionException;
import com.idverify.exception.InvalidRequestException;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.support.VerificationFixture;
import com.idverify.support.VerificationFixture.WebUser;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.IdVerificationConfirmRequest;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import feign.Request;
import feign.RetryableException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ConfirmAndRegistrationTest {

    private static final String VALID_INPUT =
            "{\"name\":\"홍길동\",\"residentRegistrationNumber\":\"900101-1234567\",\"issueDate\":\"2021.05.01\"}";

    private final VerificationFixture f = new VerificationFixture();

    @Test
    void genuineThenRegisteredSucceedsAndDropsPii() throws Exception {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any())).thenReturn(f.coreSuccess(new RegistrationResultPayload(true, "REG-1")));

        IdVerificationStatusResponse response = confirm(user, jobId, VALID_INPUT);

        assertThat(response.getStatus()).isEqualTo(VerificationStatus.AUTH_SUCCEEDED);
        assertThat(response.getNextAction()).isEqualTo(NextAction.NONE);
        assertThat(response.getCompletedAt()).isNotNull();

        ArgumentCaptor<CoreEncryptedRequest> check = ArgumentCaptor.forClass(CoreEncryptedRequest.class);
        verify(f.coreClient).checkAuthenticity(check.capture());
        JsonNode sent = f.objectMapper.readTree(new com.idverify.common.crypto.DamoCryptoModuleStub()
                .decrypt(check.getValue().getEncryptedPayload()));
        assertThat(sent.get("residentRegistrationNumber").asText()).isEqualTo("9001011234567");
        assertThat(sent.get("issueDate").asText()).isEqualTo("20210501");
        assertThat(check.getValue().getEncryptedPayload()).startsWith("DAMO_STUB:");

        String transactionId = f.repository.get(jobId).getTransactionId();
        verify(f.coreClient).register(eq(transactionId), any());
        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getRegistrationId()).isEqualTo("REG-1");
        assertThat(record.getEncryptedOcrFields()).isNull();
        assertThat(record.getEncryptedConfirmedFields()).isNull();

        assertThatThrownBy(() -> confirm(user, jobId, VALID_INPUT)).isInstanceOf(InvalidVerificationStateException.class);
    }

    @Test
    void fakeVerdictFailsAuthentication() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("FAKE")));

        IdVerificationStatusResponse response = confirm(user, jobId, VALID_INPUT);

        assertThat(response.getStatus()).isEqualTo(VerificationStatus.AUTH_FAILED);
        assertThat(response.getReasonCode()).isEqualTo(ReasonCode.AUTHENTICITY_FAKE);
        verify(f.coreClient, never()).register(any(), any());
    }

    @Test
    void communicationErrorsAreNeverTreatedAsFakeAndCanBeReconfirmed() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.coreClient.checkAuthenticity(any()))
                .thenThrow(timeout())
                .thenReturn(new CoreEncryptedResponse("9999", "core busy", null))
                .thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("SOMETHING_ELSE")))
                .thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any())).thenReturn(f.coreSuccess(new RegistrationResultPayload(true, "REG-2")));

        for (int i = 0; i < 3; i++) {
            IdVerificationStatusResponse response = confirm(user, jobId, VALID_INPUT);
            assertThat(response.getStatus()).isEqualTo(VerificationStatus.AUTHENTICITY_CHECK_ERROR);
            assertThat(response.getNextAction()).isEqualTo(NextAction.RETRY_CONFIRM);
            assertThat(response.getReasonCode()).isEqualTo(ReasonCode.AUTHENTICITY_CHECK_COMMUNICATION_ERROR);
        }

        assertThat(confirm(user, jobId, VALID_INPUT).getStatus()).isEqualTo(VerificationStatus.AUTH_SUCCEEDED);
        assertThat(f.repository.get(jobId).getConfirmAttempts()).isEqualTo(4);
    }

    @Test
    void invalidFieldsAreRejectedWithoutEchoingValues() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.DRIVER_LICENSE);

        assertThatThrownBy(() -> confirm(user, jobId,
                "{\"name\":\" \",\"residentRegistrationNumber\":\"12345\",\"issueDate\":\"20211341\"}"))
                .isInstanceOf(InvalidRequestException.class)
                .satisfies(ex -> {
                    InvalidRequestException ire = (InvalidRequestException) ex;
                    assertThat(ire.getFieldErrors().stream().map(ErrorResponse.FieldErrorDetail::getField)
                            .collect(Collectors.toList()))
                            .containsExactlyInAnyOrder("name", "residentRegistrationNumber", "issueDate",
                                    "driverLicenseNumber");
                    assertThat(ire.getFieldErrors().stream().map(ErrorResponse.FieldErrorDetail::getReason)
                            .collect(Collectors.joining())).doesNotContain("12345");
                });

        assertThatThrownBy(() -> confirm(user, jobId, "not-json")).isInstanceOf(InvalidRequestException.class);
        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.OCR_COMPLETED);
        verify(f.coreClient, never()).checkAuthenticity(any());
    }

    @Test
    void futureIssueDateIsRejectedAndDriverLicenseIsNormalized() throws Exception {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.DRIVER_LICENSE);

        assertThatThrownBy(() -> confirm(user, jobId,
                "{\"name\":\"a\",\"residentRegistrationNumber\":\"9001011234567\",\"issueDate\":\"20990101\","
                        + "\"driverLicenseNumber\":\"11-23-456789-01\"}"))
                .isInstanceOf(InvalidRequestException.class);

        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("FAKE")));
        confirm(user, jobId, "{\"name\":\"a\",\"residentRegistrationNumber\":\"9001011234567\","
                + "\"issueDate\":\"20200101\",\"driverLicenseNumber\":\"11-23-456789-01\"}");
        ArgumentCaptor<CoreEncryptedRequest> check = ArgumentCaptor.forClass(CoreEncryptedRequest.class);
        verify(f.coreClient).checkAuthenticity(check.capture());
        JsonNode sent = f.objectMapper.readTree(new com.idverify.common.crypto.DamoCryptoModuleStub()
                .decrypt(check.getValue().getEncryptedPayload()));
        assertThat(sent.get("driverLicenseNumber").asText()).isEqualTo("112345678901");
    }

    @Test
    void confirmRequiresOcrCompletedState() {
        WebUser user = f.newWebUser("user-1");
        String jobId = f.submit(user, IdCardType.RESIDENT_REGISTRATION);

        assertThatThrownBy(() -> confirm(user, jobId, VALID_INPUT)).isInstanceOf(InvalidVerificationStateException.class);
    }

    @Test
    void lostRegistrationResponseIsReconciledByInquiry() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        String transactionId = f.repository.get(jobId).getTransactionId();
        String registrationKey = f.properties.getRegistration().getReconcileKey();
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any())).thenThrow(timeout());

        IdVerificationStatusResponse response = confirm(user, jobId, VALID_INPUT);

        assertThat(response.getStatus()).isEqualTo(VerificationStatus.REGISTRATION_PENDING);
        assertThat(response.getReasonMessage()).contains("등록 확인 중");
        assertThat(f.registry.contains(registrationKey, jobId)).isTrue();
        assertThat(f.registrationService.reconcileDue(10)).isZero();

        f.clock.advance(f.properties.getRegistration().getInitialBackoff());
        when(f.coreClient.getRegistration(transactionId)).thenReturn(f.coreSuccess(new RegistrationResultPayload(true, "REG-9")));
        assertThat(f.registrationService.reconcileDue(10)).isEqualTo(1);

        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.AUTH_SUCCEEDED);
        assertThat(record.getRegistrationId()).isEqualTo("REG-9");
        assertThat(f.registry.contains(registrationKey, jobId)).isFalse();
        verify(f.coreClient, times(1)).register(any(), any());
    }

    @Test
    void notRegisteredInquiryResendsAndErrorsBackOff() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        String transactionId = f.repository.get(jobId).getTransactionId();
        String registrationKey = f.properties.getRegistration().getReconcileKey();
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any()))
                .thenThrow(timeout())
                .thenReturn(f.coreSuccess(new RegistrationResultPayload(true, "REG-3")));
        confirm(user, jobId, VALID_INPUT);

        f.clock.advance(Duration.ofSeconds(30));
        when(f.coreClient.getRegistration(transactionId)).thenThrow(timeout());
        f.registrationService.reconcileDue(10);
        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.REGISTRATION_PENDING);
        assertThat(f.registry.dueAt(registrationKey, jobId)).contains(f.clock.instant().plusSeconds(30));

        f.clock.advance(Duration.ofSeconds(30));
        doThrow(new ExternalSolutionException(ErrorCode.CORE_SYSTEM_ERROR, "CORE", 404, false, "none"))
                .when(f.coreClient).getRegistration(transactionId);
        f.registrationService.reconcileDue(10);

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.AUTH_SUCCEEDED);
        verify(f.coreClient, times(2)).register(eq(transactionId), any());
    }

    @Test
    void registrationUnresolvedAfterDeadline() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any())).thenThrow(timeout());
        confirm(user, jobId, VALID_INPUT);

        f.clock.advance(Duration.ofMinutes(31));
        f.registrationService.reconcileDue(10);

        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.REGISTRATION_UNRESOLVED);
        assertThat(record.getReasonCode()).isEqualTo(ReasonCode.REGISTRATION_UNRESOLVED);
        assertThat(record.getEncryptedConfirmedFields()).isNull();
    }

    @Test
    void definiteRegistrationRejectionFails() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any())).thenReturn(new CoreEncryptedResponse("E400", "duplicate", null));

        assertThat(confirm(user, jobId, VALID_INPUT).getStatus()).isEqualTo(VerificationStatus.REGISTRATION_FAILED);
    }

    @Test
    void pollTriggersDueRegistrationReconciliationAsynchronously() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        String transactionId = f.repository.get(jobId).getTransactionId();
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any())).thenThrow(timeout());
        confirm(user, jobId, VALID_INPUT);

        f.verificationService.getStatus(user.token, "user-1", jobId);
        assertThat(f.executor.pending()).isZero();

        f.clock.advance(f.properties.getRegistration().getInitialBackoff());
        when(f.coreClient.getRegistration(transactionId)).thenReturn(f.coreSuccess(new RegistrationResultPayload(true, "R")));
        IdVerificationStatusResponse polled = f.verificationService.getStatus(user.token, "user-1", jobId);
        assertThat(polled.getStatus()).isEqualTo(VerificationStatus.REGISTRATION_PENDING);
        assertThat(f.executor.pending()).isEqualTo(1);

        f.executor.runAll();
        assertThat(f.verificationService.getStatus(user.token, "user-1", jobId).getStatus())
                .isEqualTo(VerificationStatus.AUTH_SUCCEEDED);
    }

    @Test
    void staleAuthenticityCheckCanBeReconfirmedDirectly() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        f.repository.transition(f.repository.get(jobId), VerificationStatus.AUTHENTICITY_CHECK_IN_PROGRESS, r -> { })
                .orElseThrow();

        assertThatThrownBy(() -> confirm(user, jobId, VALID_INPUT)).isInstanceOf(InvalidVerificationStateException.class);

        f.clock.advance(f.properties.getPolicy().getInProgressStaleAfter().plusSeconds(1));
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("FAKE")));
        assertThat(confirm(user, jobId, VALID_INPUT).getStatus()).isEqualTo(VerificationStatus.AUTH_FAILED);
    }

    @Test
    void inquiryAnsweringNotRegisteredBacksOffWithoutResend() {
        WebUser user = f.newWebUser("user-1");
        String jobId = ocrCompleted(user, IdCardType.RESIDENT_REGISTRATION);
        String transactionId = f.repository.get(jobId).getTransactionId();
        when(f.coreClient.checkAuthenticity(any())).thenReturn(f.coreSuccess(new AuthenticityCheckResultPayload("GENUINE")));
        when(f.coreClient.register(any(), any())).thenThrow(timeout());
        confirm(user, jobId, VALID_INPUT);

        f.clock.advance(f.properties.getRegistration().getInitialBackoff());
        when(f.coreClient.getRegistration(transactionId)).thenReturn(f.coreSuccess(new RegistrationResultPayload(false, null)));
        f.registrationService.reconcileDue(10);

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.REGISTRATION_PENDING);
        verify(f.coreClient, times(1)).register(any(), any());
    }

    private String ocrCompleted(WebUser user, IdCardType type) {
        String jobId = f.submit(user, type);
        String transactionId = f.repository.get(jobId).getTransactionId();
        when(f.copyClient.analyze(eq(transactionId), any())).thenReturn(copyResponse(true, true, 0.95));
        f.copyCheckService.handle(jobId);
        when(f.ocrClient.extract(any())).thenReturn(f.ocrSuccess(type.name(), 0.95,
                type == IdCardType.DRIVER_LICENSE ? "112345678901" : null));
        f.verificationService.getStatus(user.token, user.userId, jobId);
        f.executor.runAll();
        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.OCR_COMPLETED);
        return jobId;
    }

    private IdVerificationStatusResponse confirm(WebUser user, String jobId, String json) {
        return f.confirmService.confirm(user.token, user.userId, jobId,
                new IdVerificationConfirmRequest(user.web.encrypt(json)));
    }

    private static RetryableException timeout() {
        Request request = Request.create(Request.HttpMethod.POST, "http://core", Collections.emptyMap(),
                "x".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8, null);
        return new RetryableException(-1, "Read timed out", Request.HttpMethod.POST, null, request);
    }
}
