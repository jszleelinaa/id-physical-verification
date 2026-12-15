package com.idverify.client.ocr;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OcrCipherConfig {

    private static final Logger log = LoggerFactory.getLogger(OcrCipherConfig.class);

    @Bean
    @ConditionalOnMissingBean(OcrMessageCipher.class)
    public OcrMessageCipher ocrMessageCipher() {
        log.warn("No OcrMessageCipher bean found; using the NON-SECURE stub. Provide the vendor cipher outside local/test.");
        return new OcrMessageCipherStub();
    }
}
