package com.idverify.verification.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.GlobalExceptionHandler;
import com.idverify.exception.VerificationNotFoundException;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import com.idverify.verification.service.IdVerificationService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = IdVerificationController.class)
@Import(GlobalExceptionHandler.class)
class IdVerificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private IdVerificationService verificationService;

    @Test
    void submitReturnsAccepted() throws Exception {
        IdVerificationSubmitRequest request = new IdVerificationSubmitRequest();
        request.setUserId("USER-1");
        request.setIdCardType(IdCardType.RESIDENT_REGISTRATION);
        request.setImageBase64(Base64.getEncoder().encodeToString("img".getBytes(StandardCharsets.UTF_8)));
        request.setChannelCode("MOBILE_APP");

        when(verificationService.submit(any(IdVerificationSubmitRequest.class)))
                .thenReturn(new IdVerificationSubmitResponse(
                        "IDV-123", "TX-123", VerificationStatus.PENDING, "1700000000-0", Instant.now()));

        mockMvc.perform(post("/api/v1/id-verifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.verificationId").value("IDV-123"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void submitValidationErrorReturnsStructuredErrorResponse() throws Exception {
        IdVerificationSubmitRequest invalid = new IdVerificationSubmitRequest();

        mockMvc.perform(post("/api/v1/id-verifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_400"))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void getStatusReturnsOk() throws Exception {
        IdVerificationStatusResponse statusResponse = new IdVerificationStatusResponse(
                "IDV-123", "TX-123", "USER-1", IdCardType.RESIDENT_REGISTRATION,
                VerificationStatus.VERIFIED, null, null, null, null,
                Instant.now(), Instant.now(), Instant.now());

        when(verificationService.getStatus("IDV-123")).thenReturn(statusResponse);

        mockMvc.perform(get("/api/v1/id-verifications/IDV-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationId").value("IDV-123"))
                .andExpect(jsonPath("$.status").value("VERIFIED"));
    }

    @Test
    void getStatusNotFoundReturns404FromGlobalExceptionHandler() throws Exception {
        when(verificationService.getStatus("IDV-NOPE"))
                .thenThrow(new VerificationNotFoundException("IDV-NOPE"));

        mockMvc.perform(get("/api/v1/id-verifications/IDV-NOPE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IDV_404"));
    }
}
