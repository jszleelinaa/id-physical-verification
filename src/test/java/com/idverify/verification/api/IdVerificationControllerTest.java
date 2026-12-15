package com.idverify.verification.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ForbiddenException;
import com.idverify.exception.GlobalExceptionHandler;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.exception.UnauthorizedException;
import com.idverify.exception.VerificationNotFoundException;
import com.idverify.session.EncryptedPayload;
import com.idverify.session.SessionConfig;
import com.idverify.session.SessionController;
import com.idverify.session.WebSessionService;
import com.idverify.session.dto.SessionIssueRequest;
import com.idverify.session.dto.SessionIssueResponse;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import com.idverify.verification.service.ConfirmService;
import com.idverify.verification.service.IdVerificationService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {IdVerificationController.class, SessionController.class})
@Import({GlobalExceptionHandler.class, SessionConfig.class})
class IdVerificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private IdVerificationService verificationService;

    @MockBean
    private ConfirmService confirmService;

    @MockBean
    private WebSessionService webSessionService;

    @Test
    void missingUserIsUnauthorizedEvenWithInvalidBody() throws Exception {
        mockMvc.perform(post("/api/v1/id-verifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_401"));
        mockMvc.perform(post("/api/v1/id-verifications/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"webPublicKey\":\"x\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(verificationService, webSessionService);
    }

    @Test
    void sessionIssueReturnsCreated() throws Exception {
        when(webSessionService.issue("user-1", "PUBKEY"))
                .thenReturn(new SessionIssueResponse("tok", "wrapped", Instant.parse("2024-05-01T00:40:00Z")));

        mockMvc.perform(post("/api/v1/id-verifications/sessions")
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SessionIssueRequest("PUBKEY"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("tok"))
                .andExpect(jsonPath("$.encryptedSessionKey").value("wrapped"));
    }

    @Test
    void submitReturnsAcceptedWithJobId() throws Exception {
        when(verificationService.submit(eq("tok"), eq("user-1"), any(IdVerificationSubmitRequest.class)))
                .thenReturn(new IdVerificationSubmitResponse("IDV-1", VerificationStatus.RECEIVED, Instant.now()));

        mockMvc.perform(post("/api/v1/id-verifications")
                        .header("X-User-Id", "user-1")
                        .header("X-Session-Token", "tok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validSubmit())))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.jobId").value("IDV-1"))
                .andExpect(jsonPath("$.status").value("RECEIVED"));
    }

    @Test
    void submitValidationErrorReturns400() throws Exception {
        IdVerificationSubmitRequest invalid = validSubmit();
        invalid.setEncryptedImage(new EncryptedPayload("", null));

        mockMvc.perform(post("/api/v1/id-verifications")
                        .header("X-User-Id", "user-1")
                        .header("X-Session-Token", "tok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_400"))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void sessionErrorsMapTo401And403() throws Exception {
        when(verificationService.submit(eq(null), eq("user-1"), any()))
                .thenThrow(new UnauthorizedException(ErrorCode.SESSION_INVALID));
        when(verificationService.submit(eq("tok"), eq("user-2"), any()))
                .thenThrow(new ForbiddenException(ErrorCode.SESSION_USER_MISMATCH));

        mockMvc.perform(post("/api/v1/id-verifications")
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validSubmit())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_401"));
        mockMvc.perform(post("/api/v1/id-verifications")
                        .header("X-User-Id", "user-2")
                        .header("X-Session-Token", "tok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validSubmit())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SESSION_403"));
    }

    @Test
    void statusOfForeignJobIs404AndRetryConflictIs409() throws Exception {
        when(verificationService.getStatus("tok", "user-1", "IDV-X"))
                .thenThrow(new VerificationNotFoundException("IDV-X"));
        when(verificationService.retry("tok", "user-1", "IDV-Y"))
                .thenThrow(new InvalidVerificationStateException("IDV-Y", "RECEIVED", "retry"));

        mockMvc.perform(get("/api/v1/id-verifications/IDV-X")
                        .header("X-User-Id", "user-1")
                        .header("X-Session-Token", "tok"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IDV_404"));
        mockMvc.perform(post("/api/v1/id-verifications/IDV-Y/retry")
                        .header("X-User-Id", "user-1")
                        .header("X-Session-Token", "tok"))
                .andExpect(status().isConflict());
    }

    @Test
    void confirmRequiresEncryptedInput() throws Exception {
        mockMvc.perform(post("/api/v1/id-verifications/IDV-1/confirm")
                        .header("X-User-Id", "user-1")
                        .header("X-Session-Token", "tok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(confirmService);
    }

    private IdVerificationSubmitRequest validSubmit() {
        IdVerificationSubmitRequest request = new IdVerificationSubmitRequest();
        request.setIdCardType(IdCardType.RESIDENT_REGISTRATION);
        request.setChannelCode("MOBILE");
        request.setEncryptedImage(new EncryptedPayload("aXY=", "Y2lwaGVy"));
        return request;
    }
}
