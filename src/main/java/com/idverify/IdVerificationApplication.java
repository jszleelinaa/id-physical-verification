package com.idverify;

import com.idverify.client.common.ExternalSolutionProperties;
import com.idverify.verification.config.IdVerificationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients(basePackages = "com.idverify.client")
@EnableConfigurationProperties({
        ExternalSolutionProperties.class,
        IdVerificationProperties.class
})
public class IdVerificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdVerificationApplication.class, args);
    }
}
