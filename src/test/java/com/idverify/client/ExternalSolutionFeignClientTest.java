package com.idverify.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.idverify.client.copydetection.CopyDetectionFeignClient;
import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import com.idverify.client.ocr.OcrFeignClient;
import com.idverify.client.ocr.dto.OcrExtractRequest;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ExternalSolutionException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
class ExternalSolutionFeignClientTest {

    private static WireMockServer ocrMockServer;
    private static WireMockServer copyDetectionMockServer;

    @Autowired
    private OcrFeignClient ocrFeignClient;

    @Autowired
    private CopyDetectionFeignClient copyDetectionFeignClient;

    @BeforeAll
    static void startWireMock() {
        ocrMockServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        copyDetectionMockServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        ocrMockServer.start();
        copyDetectionMockServer.start();
    }

    @AfterAll
    static void stopWireMock() {
        if (ocrMockServer != null) {
            ocrMockServer.stop();
        }
        if (copyDetectionMockServer != null) {
            copyDetectionMockServer.stop();
        }
    }

    @BeforeEach
    void resetStubs() {
        ocrMockServer.resetAll();
        copyDetectionMockServer.resetAll();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("external.ocr.base-url", () -> "http://localhost:" + ocrMockServer.port());
        registry.add("external.ocr.api-key", () -> "test-ocr-key");
        registry.add("external.copy-detection.base-url", () -> "http://localhost:" + copyDetectionMockServer.port());
        registry.add("external.copy-detection.api-key", () -> "test-copy-key");
    }

    @Test
    void ocrFeignClientSendsApiKeyAndParsesResponse() {
        ocrMockServer.stubFor(post(urlEqualTo("/api/v1/ocr/extract"))
                .withHeader("X-API-KEY", equalTo("test-ocr-key"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"success\":true,\"detectedIdCardType\":\"RESIDENT_REGISTRATION\","
                                + "\"name\":\"홍길동\",\"residentRegistrationNumber\":\"900101-1234567\","
                                + "\"issueDate\":\"20210501\",\"confidenceScore\":0.95}")));

        OcrExtractResponse response = ocrFeignClient.extract(
                new OcrExtractRequest("TX-1", "RESIDENT_REGISTRATION", "aW1n", true));

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getName()).isEqualTo("홍길동");
        assertThat(response.getConfidenceScore()).isEqualTo(0.95);
    }

    @Test
    void copyDetectionFeignClientSendsApiKeyAndParsesResponse() {
        copyDetectionMockServer.stubFor(post(urlEqualTo("/api/v1/copy-detection/analyze"))
                .withHeader("X-API-KEY", equalTo("test-copy-key"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"success\":true,\"genuine\":true,\"realScore\":0.93,\"spoofType\":\"NONE\"}")));

        CopyDetectionResponse response = copyDetectionFeignClient.analyze(
                new CopyDetectionRequest("TX-1", "RESIDENT_REGISTRATION", "aW1n", "iOS-17"));

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.isGenuine()).isTrue();
        assertThat(response.getRealScore()).isEqualTo(0.93);
    }

    @Test
    void ocrFeignClientMaps503ToRetryableExternalSolutionException() {
        ocrMockServer.stubFor(post(urlEqualTo("/api/v1/ocr/extract"))
                .willReturn(aResponse().withStatus(503).withBody("temporarily unavailable")));

        assertThatThrownBy(() -> ocrFeignClient.extract(
                new OcrExtractRequest("TX-2", "RESIDENT_REGISTRATION", "aW1n", true)))
                .isInstanceOf(ExternalSolutionException.class)
                .satisfies(ex -> {
                    ExternalSolutionException ese = (ExternalSolutionException) ex;
                    assertThat(ese.getErrorCode()).isEqualTo(ErrorCode.OCR_SOLUTION_ERROR);
                    assertThat(ese.isRetryable()).isTrue();
                    assertThat(ese.getRemoteStatus()).isEqualTo(503);
                });
    }

    @Test
    void copyDetectionFeignClientMaps400ToNonRetryableExternalSolutionException() {
        copyDetectionMockServer.stubFor(post(urlEqualTo("/api/v1/copy-detection/analyze"))
                .willReturn(aResponse().withStatus(400).withBody("bad image payload")));

        assertThatThrownBy(() -> copyDetectionFeignClient.analyze(
                new CopyDetectionRequest("TX-3", "RESIDENT_REGISTRATION", "aW1n", "Android")))
                .isInstanceOf(ExternalSolutionException.class)
                .satisfies(ex -> {
                    ExternalSolutionException ese = (ExternalSolutionException) ex;
                    assertThat(ese.getErrorCode()).isEqualTo(ErrorCode.COPY_DETECTION_SOLUTION_ERROR);
                    assertThat(ese.isRetryable()).isFalse();
                    assertThat(ese.getRemoteStatus()).isEqualTo(400);
                });
    }
}
