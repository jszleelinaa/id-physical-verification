package com.idverify.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.idverify.client.common.ExternalCallOutcome;
import com.idverify.client.copydetection.CopyDetectionFeignClient;
import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import com.idverify.client.core.CoreSystemFeignClient;
import com.idverify.client.core.dto.CoreEncryptedRequest;
import com.idverify.client.core.dto.CoreEncryptedResponse;
import com.idverify.client.ocr.OcrFeignClient;
import com.idverify.client.ocr.OcrMessageCipher;
import com.idverify.client.ocr.dto.OcrExtractRequest;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ExternalSolutionException;
import feign.RetryableException;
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

    private static WireMockServer ocrServer;
    private static WireMockServer copyDetectionServer;
    private static WireMockServer coreSystemServer;

    @Autowired
    private OcrFeignClient ocrFeignClient;

    @Autowired
    private CopyDetectionFeignClient copyDetectionFeignClient;

    @Autowired
    private CoreSystemFeignClient coreSystemFeignClient;

    @Autowired
    private OcrMessageCipher ocrMessageCipher;

    @BeforeAll
    static void startWireMock() {
        ocrServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        copyDetectionServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        coreSystemServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        ocrServer.start();
        copyDetectionServer.start();
        coreSystemServer.start();
    }

    @AfterAll
    static void stopWireMock() {
        ocrServer.stop();
        copyDetectionServer.stop();
        coreSystemServer.stop();
    }

    @BeforeEach
    void resetStubs() {
        ocrServer.resetAll();
        copyDetectionServer.resetAll();
        coreSystemServer.resetAll();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("external.ocr.base-url", () -> "http://localhost:" + ocrServer.port());
        registry.add("external.ocr.api-key", () -> "test-ocr-key");
        registry.add("external.copy-detection.base-url", () -> "http://localhost:" + copyDetectionServer.port());
        registry.add("external.copy-detection.api-key", () -> "test-copy-key");
        registry.add("external.core-system.base-url", () -> "http://localhost:" + coreSystemServer.port());
        registry.add("external.core-system.api-key", () -> "test-core-key");
    }

    @Test
    void ocrClientSendsEncryptedEnvelopeAndParsesEncryptedResponse() {
        String encryptedResult = ocrMessageCipher.encrypt("{\"name\":\"x\"}");
        ocrServer.stubFor(post(urlEqualTo("/api/v1/ocr/extract"))
                .withHeader("X-API-KEY", equalTo("test-ocr-key"))
                .withRequestBody(equalToJson("{\"transactionId\":\"TX-1\",\"idCardType\":\"RESIDENT_REGISTRATION\","
                        + "\"encryptedPayload\":\"OCR_STUB:e30=\"}"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"resultCode\":\"0000\",\"resultMessage\":\"OK\",\"encryptedPayload\":\""
                                + encryptedResult + "\"}")));

        OcrExtractResponse response = ocrFeignClient.extract(
                new OcrExtractRequest("TX-1", "RESIDENT_REGISTRATION", ocrMessageCipher.encrypt("{}")));

        assertThat(response.isSuccess()).isTrue();
        assertThat(ocrMessageCipher.decrypt(response.getEncryptedPayload())).isEqualTo("{\"name\":\"x\"}");
    }

    @Test
    void ocrClientMaps503ToAmbiguousRetryableException() {
        ocrServer.stubFor(post(urlEqualTo("/api/v1/ocr/extract"))
                .willReturn(aResponse().withStatus(503).withBody("temporarily unavailable")));

        assertThatThrownBy(() -> ocrFeignClient.extract(new OcrExtractRequest("TX-2", "RESIDENT_REGISTRATION", "p")))
                .isInstanceOf(ExternalSolutionException.class)
                .satisfies(ex -> {
                    ExternalSolutionException ese = (ExternalSolutionException) ex;
                    assertThat(ese.getErrorCode()).isEqualTo(ErrorCode.OCR_SOLUTION_ERROR);
                    assertThat(ese.isRetryable()).isTrue();
                    assertThat(ExternalCallOutcome.classify(ese)).isEqualTo(ExternalCallOutcome.AMBIGUOUS);
                });
    }

    @Test
    void copyDetectionAnalyzeSendsIdempotencyKey() {
        copyDetectionServer.stubFor(post(urlEqualTo("/api/v1/copy-detection/analyze"))
                .withHeader("X-API-KEY", equalTo("test-copy-key"))
                .withHeader("X-Idempotency-Key", equalTo("TX-1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"success\":true,\"genuine\":true,\"realScore\":0.93,\"spoofType\":\"NONE\"}")));

        CopyDetectionResponse response = copyDetectionFeignClient.analyze("TX-1",
                new CopyDetectionRequest("TX-1", "RESIDENT_REGISTRATION", "aW1n", "iOS-17"));

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.isGenuine()).isTrue();
        assertThat(response.getRealScore()).isEqualTo(0.93);
    }

    @Test
    void copyDetectionAnalyze400IsDefiniteRejection() {
        copyDetectionServer.stubFor(post(urlEqualTo("/api/v1/copy-detection/analyze"))
                .willReturn(aResponse().withStatus(400).withBody("bad image payload")));

        assertThatThrownBy(() -> copyDetectionFeignClient.analyze("TX-3",
                new CopyDetectionRequest("TX-3", "RESIDENT_REGISTRATION", "aW1n", "Android")))
                .isInstanceOf(ExternalSolutionException.class)
                .satisfies(ex -> {
                    ExternalSolutionException ese = (ExternalSolutionException) ex;
                    assertThat(ese.getErrorCode()).isEqualTo(ErrorCode.COPY_DETECTION_SOLUTION_ERROR);
                    assertThat(ese.isRetryable()).isFalse();
                    assertThat(ExternalCallOutcome.classify(ese)).isEqualTo(ExternalCallOutcome.REJECTED);
                });
    }

    @Test
    void copyDetectionResultInquiryParsesResultAndMaps404ToNotFound() {
        copyDetectionServer.stubFor(get(urlEqualTo("/api/v1/copy-detection/results/TX-4"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"success\":true,\"genuine\":false,\"realScore\":0.10,\"spoofType\":\"SCREEN\"}")));
        copyDetectionServer.stubFor(get(urlEqualTo("/api/v1/copy-detection/results/TX-404"))
                .willReturn(aResponse().withStatus(404)));

        CopyDetectionResponse found = copyDetectionFeignClient.getResult("TX-4");
        assertThat(found.isGenuine()).isFalse();

        assertThatThrownBy(() -> copyDetectionFeignClient.getResult("TX-404"))
                .satisfies(ex -> assertThat(ExternalCallOutcome.classify(ex)).isEqualTo(ExternalCallOutcome.NOT_FOUND));
    }

    @Test
    void coreSystemClientCallsAllThreeEndpoints() {
        String envelope = "{\"resultCode\":\"0000\",\"resultMessage\":\"OK\",\"encryptedPayload\":\"DAMO_STUB:e30=\"}";
        coreSystemServer.stubFor(post(urlEqualTo("/api/v1/authenticity/check"))
                .withHeader("X-API-KEY", equalTo("test-core-key"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(envelope)));
        coreSystemServer.stubFor(post(urlEqualTo("/api/v1/physical-verification/registrations"))
                .withHeader("X-Idempotency-Key", equalTo("TX-5"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(envelope)));
        coreSystemServer.stubFor(get(urlEqualTo("/api/v1/physical-verification/registrations/TX-5"))
                .willReturn(aResponse().withStatus(404)));

        CoreEncryptedResponse check = coreSystemFeignClient.checkAuthenticity(new CoreEncryptedRequest("TX-5", "DAMO_STUB:e30="));
        CoreEncryptedResponse register = coreSystemFeignClient.register("TX-5", new CoreEncryptedRequest("TX-5", "DAMO_STUB:e30="));

        assertThat(check.isSuccess()).isTrue();
        assertThat(register.getEncryptedPayload()).isEqualTo("DAMO_STUB:e30=");
        coreSystemServer.verify(postRequestedFor(urlEqualTo("/api/v1/physical-verification/registrations"))
                .withRequestBody(equalToJson("{\"transactionId\":\"TX-5\",\"encryptedPayload\":\"DAMO_STUB:e30=\"}")));
        assertThatThrownBy(() -> coreSystemFeignClient.getRegistration("TX-5"))
                .isInstanceOf(ExternalSolutionException.class)
                .satisfies(ex -> {
                    assertThat(((ExternalSolutionException) ex).getErrorCode()).isEqualTo(ErrorCode.CORE_SYSTEM_ERROR);
                    assertThat(ExternalCallOutcome.classify(ex)).isEqualTo(ExternalCallOutcome.NOT_FOUND);
                });
    }

    @Test
    void connectionFailureIsAmbiguous() {
        int port = coreSystemServer.port();
        coreSystemServer.stop();
        try {
            assertThatThrownBy(() -> coreSystemFeignClient.checkAuthenticity(new CoreEncryptedRequest("TX-6", "x")))
                    .isInstanceOf(RetryableException.class)
                    .satisfies(ex -> assertThat(ExternalCallOutcome.classify(ex)).isEqualTo(ExternalCallOutcome.AMBIGUOUS));
        } finally {
            coreSystemServer = new WireMockServer(WireMockConfiguration.wireMockConfig().port(port));
            coreSystemServer.start();
        }
    }
}
