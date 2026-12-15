package com.idverify.client.copydetection;

import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(
        name = "copy-detection-solution",
        url = "${external.copy-detection.base-url}",
        configuration = CopyDetectionFeignConfig.class
)
public interface CopyDetectionFeignClient {

    String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";

    @PostMapping(
            value = "/api/v1/copy-detection/analyze",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    CopyDetectionResponse analyze(
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @RequestBody CopyDetectionRequest request);

    /**
     * Result inquiry by transaction id (assumed contract). HTTP 404 means the solution has no record of the request.
     */
    @GetMapping(
            value = "/api/v1/copy-detection/results/{transactionId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    CopyDetectionResponse getResult(@PathVariable("transactionId") String transactionId);
}
