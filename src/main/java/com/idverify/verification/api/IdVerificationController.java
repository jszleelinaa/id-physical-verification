package com.idverify.verification.api;

import com.idverify.session.AuthenticatedUserInterceptor;
import com.idverify.session.SessionController;
import com.idverify.verification.dto.IdVerificationConfirmRequest;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import com.idverify.verification.service.ConfirmService;
import com.idverify.verification.service.IdVerificationService;
import javax.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/id-verifications")
public class IdVerificationController {

    private final IdVerificationService verificationService;
    private final ConfirmService confirmService;

    public IdVerificationController(IdVerificationService verificationService, ConfirmService confirmService) {
        this.verificationService = verificationService;
        this.confirmService = confirmService;
    }

    @PostMapping
    public ResponseEntity<IdVerificationSubmitResponse> submit(
            @RequestAttribute(AuthenticatedUserInterceptor.USER_ID_ATTRIBUTE) String userId,
            @RequestHeader(value = SessionController.SESSION_TOKEN_HEADER, required = false) String sessionToken,
            @Valid @RequestBody IdVerificationSubmitRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(verificationService.submit(sessionToken, userId, request));
    }

    @GetMapping("/{jobId}")
    public ResponseEntity<IdVerificationStatusResponse> getStatus(
            @RequestAttribute(AuthenticatedUserInterceptor.USER_ID_ATTRIBUTE) String userId,
            @RequestHeader(value = SessionController.SESSION_TOKEN_HEADER, required = false) String sessionToken,
            @PathVariable String jobId) {
        return ResponseEntity.ok(verificationService.getStatus(sessionToken, userId, jobId));
    }

    @PostMapping("/{jobId}/confirm")
    public ResponseEntity<IdVerificationStatusResponse> confirm(
            @RequestAttribute(AuthenticatedUserInterceptor.USER_ID_ATTRIBUTE) String userId,
            @RequestHeader(value = SessionController.SESSION_TOKEN_HEADER, required = false) String sessionToken,
            @PathVariable String jobId,
            @Valid @RequestBody IdVerificationConfirmRequest request) {
        return ResponseEntity.ok(confirmService.confirm(sessionToken, userId, jobId, request));
    }

    @PostMapping("/{jobId}/retry")
    public ResponseEntity<IdVerificationSubmitResponse> retry(
            @RequestAttribute(AuthenticatedUserInterceptor.USER_ID_ATTRIBUTE) String userId,
            @RequestHeader(value = SessionController.SESSION_TOKEN_HEADER, required = false) String sessionToken,
            @PathVariable String jobId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(verificationService.retry(sessionToken, userId, jobId));
    }
}
