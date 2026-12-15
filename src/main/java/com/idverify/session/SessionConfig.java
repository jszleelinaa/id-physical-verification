package com.idverify.session;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(WebSessionProperties.class)
public class SessionConfig {

    @Bean
    @ConditionalOnMissingBean(UserContextResolver.class)
    public UserContextResolver userContextResolver() {
        return new HeaderUserContextResolver();
    }
}
