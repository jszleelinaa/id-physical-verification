package com.idverify.client.core;

import com.idverify.client.core.dto.CoreEncryptedRequest;
import com.idverify.client.core.dto.CoreEncryptedResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * Core (기간계) system client. The contract is assumed: every payload is D'Amo-encrypted JSON.
 */
@FeignClient(
        name = "core-system",
        url = "${external.core-system.base-url}",
        configuration = CoreSystemFeignConfig.class
)
public interface CoreSystemFeignClient {

    String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";

    @PostMapping(
            value = "/api/v1/authenticity/check",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    CoreEncryptedResponse checkAuthenticity(@RequestBody CoreEncryptedRequest request);

    @PostMapping(
            value = "/api/v1/physical-verification/registrations",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    CoreEncryptedResponse register(
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @RequestBody CoreEncryptedRequest request);

    /**
     * HTTP 404 means the core system has no registration for the transaction.
     */
    @GetMapping(
            value = "/api/v1/physical-verification/registrations/{transactionId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    CoreEncryptedResponse getRegistration(@PathVariable("transactionId") String transactionId);
}
