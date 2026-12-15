package com.idverify.client.ocr;

import com.idverify.client.common.ExternalSolutionProperties;
import com.idverify.client.common.SolutionFeignErrorDecoder;
import com.idverify.exception.ErrorCode;
import feign.RequestInterceptor;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;

/**
 * Per-client Feign configuration scoped exclusively to {@link OcrFeignClient}.
 * Intentionally NOT annotated with @Configuration to avoid polluting global Feign beans.
 */
public class OcrFeignConfig {

    @Bean
    public RequestInterceptor ocrAuthInterceptor(ExternalSolutionProperties properties) {
        return template -> {
            ExternalSolutionProperties.Endpoint ocr = properties.getOcr();
            if (ocr.getApiKey() != null && !ocr.getApiKey().isBlank()) {
                template.header(ocr.getApiKeyHeader(), ocr.getApiKey());
            }
        };
    }

    @Bean
    public ErrorDecoder ocrErrorDecoder() {
        return new SolutionFeignErrorDecoder("OCR_SOLUTION", ErrorCode.OCR_SOLUTION_ERROR);
    }

    @Bean
    public Retryer ocrRetryer() {
        // Retries are orchestrated centrally at the Redis Stream Queue level to keep latency bounded.
        return Retryer.NEVER_RETRY;
    }
}
