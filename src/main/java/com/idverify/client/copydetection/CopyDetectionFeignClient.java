package com.idverify.client.copydetection;

import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "copy-detection-solution",
        url = "${external.copy-detection.base-url}",
        configuration = CopyDetectionFeignConfig.class
)
public interface CopyDetectionFeignClient {

    @PostMapping(
            value = "/api/v1/copy-detection/analyze",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    CopyDetectionResponse analyze(@RequestBody CopyDetectionRequest request);
}
