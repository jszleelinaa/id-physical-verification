package com.idverify.client.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "external")
public class ExternalSolutionProperties {

    private Endpoint ocr = new Endpoint();
    private Endpoint copyDetection = new Endpoint();
    private Endpoint coreSystem = new Endpoint();

    public Endpoint getCoreSystem() {
        return coreSystem;
    }

    public void setCoreSystem(Endpoint coreSystem) {
        this.coreSystem = coreSystem;
    }

    public Endpoint getOcr() {
        return ocr;
    }

    public void setOcr(Endpoint ocr) {
        this.ocr = ocr;
    }

    public Endpoint getCopyDetection() {
        return copyDetection;
    }

    public void setCopyDetection(Endpoint copyDetection) {
        this.copyDetection = copyDetection;
    }

    public static class Endpoint {
        private String baseUrl;
        private String apiKey;
        private String apiKeyHeader = "X-API-KEY";

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getApiKeyHeader() {
            return apiKeyHeader;
        }

        public void setApiKeyHeader(String apiKeyHeader) {
            this.apiKeyHeader = apiKeyHeader;
        }
    }
}
