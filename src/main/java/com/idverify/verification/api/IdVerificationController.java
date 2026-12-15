package com.idverify.verification.api;

import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import com.idverify.verification.service.IdVerificationService;
import javax.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/id-verifications")
public class IdVerificationController {

    private final IdVerificationService verificationService;

    public IdVerificationController(IdVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @PostMapping
    public ResponseEntity<IdVerificationSubmitResponse> submit(
            @Valid @RequestBody IdVerificationSubmitRequest request) {
        IdVerificationSubmitResponse response = verificationService.submit(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/{verificationId}")
    public ResponseEntity<IdVerificationStatusResponse> getStatus(@PathVariable String verificationId) {
        return ResponseEntity.ok(verificationService.getStatus(verificationId));
    }

    @PostMapping("/{verificationId}/retry")
    public ResponseEntity<IdVerificationSubmitResponse> retry(@PathVariable String verificationId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(verificationService.retry(verificationId));
    }
}
