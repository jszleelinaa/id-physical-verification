package com.idverify.session;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SessionWebConfig implements WebMvcConfigurer {

    private final UserContextResolver userContextResolver;

    public SessionWebConfig(UserContextResolver userContextResolver) {
        this.userContextResolver = userContextResolver;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthenticatedUserInterceptor(userContextResolver))
                .addPathPatterns("/api/v1/id-verifications", "/api/v1/id-verifications/**");
    }
}
