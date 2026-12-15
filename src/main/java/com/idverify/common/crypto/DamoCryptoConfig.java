package com.idverify.common.crypto;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DamoCryptoConfig {

    @Bean
    @ConditionalOnMissingBean(DamoCryptoModule.class)
    public DamoCryptoModule damoCryptoModule() {
        return new DamoCryptoModuleStub();
    }
}
