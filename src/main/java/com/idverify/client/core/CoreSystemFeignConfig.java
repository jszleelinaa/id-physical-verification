package com.idverify.client.core;

import com.idverify.client.common.ExternalSolutionProperties;
import com.idverify.client.common.SolutionFeignErrorDecoder;
import com.idverify.exception.ErrorCode;
import feign.RequestInterceptor;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;

/**
 * Per-client Feign configuration scoped exclusively to {@link CoreSystemFeignClient}.
 * Intentionally NOT annotated with @Configuration to avoid polluting global Feign beans.
 */
public class CoreSystemFeignConfig {

    @Bean
    public RequestInterceptor coreSystemAuthInterceptor(ExternalSolutionProperties properties) {
        return template -> {
            ExternalSolutionProperties.Endpoint coreSystem = properties.getCoreSystem();
            if (coreSystem.getApiKey() != null && !coreSystem.getApiKey().isBlank()) {
                template.header(coreSystem.getApiKeyHeader(), coreSystem.getApiKey());
            }
        };
    }

    @Bean
    public ErrorDecoder coreSystemErrorDecoder() {
        return new SolutionFeignErrorDecoder("CORE_SYSTEM", ErrorCode.CORE_SYSTEM_ERROR);
    }

    @Bean
    public Retryer coreSystemRetryer() {
        // Ambiguous outcomes are resolved by registration reconciliation, never by blind transport retries.
        return Retryer.NEVER_RETRY;
    }
}
