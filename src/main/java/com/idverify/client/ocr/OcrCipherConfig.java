package com.idverify.client.ocr;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OcrCipherConfig {

    @Bean
    @ConditionalOnMissingBean(OcrMessageCipher.class)
    public OcrMessageCipher ocrMessageCipher() {
        return new OcrMessageCipherStub();
    }
}
