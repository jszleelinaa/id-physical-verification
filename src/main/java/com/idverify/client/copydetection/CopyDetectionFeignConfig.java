package com.idverify.client.copydetection;

import com.idverify.client.common.ExternalSolutionProperties;
import com.idverify.client.common.SolutionFeignErrorDecoder;
import com.idverify.exception.ErrorCode;
import feign.RequestInterceptor;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;

/**
 * Per-client Feign configuration scoped exclusively to {@link CopyDetectionFeignClient}.
 * Intentionally NOT annotated with @Configuration to avoid polluting global Feign beans.
 */
public class CopyDetectionFeignConfig {

    @Bean
    public RequestInterceptor copyDetectionAuthInterceptor(ExternalSolutionProperties properties) {
        return template -> {
            ExternalSolutionProperties.Endpoint copyDetection = properties.getCopyDetection();
            if (copyDetection.getApiKey() != null && !copyDetection.getApiKey().isBlank()) {
                template.header(copyDetection.getApiKeyHeader(), copyDetection.getApiKey());
            }
        };
    }

    @Bean
    public ErrorDecoder copyDetectionErrorDecoder() {
        return new SolutionFeignErrorDecoder("COPY_DETECTION_SOLUTION", ErrorCode.COPY_DETECTION_SOLUTION_ERROR);
    }

    @Bean
    public Retryer copyDetectionRetryer() {
        // Retries are orchestrated centrally at the Redis Stream Queue level to keep latency bounded.
        return Retryer.NEVER_RETRY;
    }
}
