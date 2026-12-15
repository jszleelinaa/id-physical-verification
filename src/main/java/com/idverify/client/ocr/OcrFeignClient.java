package com.idverify.client.ocr;

import com.idverify.client.ocr.dto.OcrExtractRequest;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "ocr-solution",
        url = "${external.ocr.base-url}",
        configuration = OcrFeignConfig.class
)
public interface OcrFeignClient {

    @PostMapping(
            value = "/api/v1/ocr/extract",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    OcrExtractResponse extract(@RequestBody OcrExtractRequest request);
}
