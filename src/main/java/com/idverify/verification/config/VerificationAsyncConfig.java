package com.idverify.verification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableScheduling
public class VerificationAsyncConfig {

    public static final String EXECUTOR_BEAN = "verificationTaskExecutor";

    /**
     * Bounded executor for AP-side OCR and on-poll registration reconciliation. Uses the default abort policy so
     * a saturated pool rejects work instead of blocking the polling request thread.
     */
    @Bean(name = EXECUTOR_BEAN)
    public ThreadPoolTaskExecutor verificationTaskExecutor(IdVerificationProperties properties) {
        IdVerificationProperties.Executor config = properties.getExecutor();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("idv-ap-");
        executor.setCorePoolSize(config.getCorePoolSize());
        executor.setMaxPoolSize(config.getMaxPoolSize());
        executor.setQueueCapacity(config.getQueueCapacity());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        executor.initialize();
        return executor;
    }
}
