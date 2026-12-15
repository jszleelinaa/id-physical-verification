package com.idverify.support;

import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.client.copydetection.CopyDetectionFeignClient;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import com.idverify.client.core.CoreSystemFeignClient;
import com.idverify.client.core.dto.CoreEncryptedResponse;
import com.idverify.client.ocr.OcrFeignClient;
import com.idverify.client.ocr.OcrMessageCipherStub;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import com.idverify.client.ocr.dto.OcrResultPayload;
import com.idverify.common.crypto.DamoCryptoModuleStub;
import com.idverify.common.crypto.DamoJsonCodec;
import com.idverify.config.JacksonConfig;
import com.idverify.queue.redis.RedisStreamProducer;
import com.idverify.session.SessionCipher;
import com.idverify.session.WebPublicKeyCipher;
import com.idverify.session.WebSessionProperties;
import com.idverify.session.WebSessionService;
import com.idverify.session.dto.SessionIssueResponse;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.service.ConfirmInputValidator;
import com.idverify.verification.service.ConfirmService;
import com.idverify.verification.service.CopyCheckService;
import com.idverify.verification.service.IdVerificationService;
import com.idverify.verification.service.JobAccessService;
import com.idverify.verification.service.OcrService;
import com.idverify.verification.service.RegistrationService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * Wires the real verification services against in-memory Redis fakes and mocked Feign clients.
 */
public class VerificationFixture {

    public static final byte[] IMAGE = "fake-id-card-jpeg-bytes".getBytes(StandardCharsets.UTF_8);

    public final ObjectMapper objectMapper = new JacksonConfig().objectMapper();
    public final MutableClock clock = new MutableClock(Instant.parse("2024-05-01T03:00:00Z"));
    public final IdVerificationProperties properties = new IdVerificationProperties();
    public final DamoJsonCodec damoJsonCodec = new DamoJsonCodec(new DamoCryptoModuleStub(), objectMapper);
    public final OcrMessageCipherStub ocrCipher = new OcrMessageCipherStub();

    public final InMemoryWebSessionRepository sessionRepository = new InMemoryWebSessionRepository();
    public final InMemoryIdVerificationStateRepository repository =
            new InMemoryIdVerificationStateRepository(objectMapper, properties, clock);
    public final InMemoryJobLockManager lockManager = new InMemoryJobLockManager();
    public final InMemoryReconciliationRegistry registry = new InMemoryReconciliationRegistry();
    public final ManualExecutor executor = new ManualExecutor();

    public final CopyDetectionFeignClient copyClient = mock(CopyDetectionFeignClient.class);
    public final OcrFeignClient ocrClient = mock(OcrFeignClient.class);
    public final CoreSystemFeignClient coreClient = mock(CoreSystemFeignClient.class);
    public final RedisStreamProducer producer = mock(RedisStreamProducer.class);

    public final WebSessionService sessionService;
    public final CopyCheckService copyCheckService;
    public final OcrService ocrService;
    public final RegistrationService registrationService;
    public final ConfirmService confirmService;
    public final IdVerificationService verificationService;

    public VerificationFixture() {
        WebSessionProperties sessionProperties = new WebSessionProperties();
        sessionService = new WebSessionService(sessionRepository, new SessionCipher(),
                new WebPublicKeyCipher(sessionProperties), new DamoCryptoModuleStub(), sessionProperties, clock);
        JobAccessService jobAccessService = new JobAccessService(repository);
        copyCheckService = new CopyCheckService(repository, registry, sessionService, copyClient, properties, clock);
        ocrService = new OcrService(repository, lockManager, sessionService, ocrClient, ocrCipher, damoJsonCodec,
                objectMapper, properties, executor, clock);
        registrationService = new RegistrationService(repository, registry, lockManager, coreClient, damoJsonCodec,
                properties, executor, clock);
        confirmService = new ConfirmService(jobAccessService, sessionService, repository,
                new ConfirmInputValidator(clock), coreClient, registrationService, damoJsonCodec, objectMapper, properties,
                clock);
        verificationService = new IdVerificationService(sessionService, jobAccessService, repository, producer,
                copyCheckService, ocrService, confirmService, registrationService, damoJsonCodec, objectMapper, properties, clock);
    }

    public WebUser newWebUser(String userId) {
        WebClientSimulator web = new WebClientSimulator(2048);
        SessionIssueResponse issued = sessionService.issue(userId, web.publicKeyBase64());
        web.acceptWrappedSessionKey(issued.getEncryptedSessionKey());
        return new WebUser(userId, issued.getToken(), web);
    }

    public IdVerificationSubmitRequest submitRequest(WebUser user, IdCardType type) {
        IdVerificationSubmitRequest request = new IdVerificationSubmitRequest();
        request.setIdCardType(type);
        request.setChannelCode("MOBILE");
        request.setDeviceInfo("iOS-17");
        request.setEncryptedImage(user.web.encrypt(IMAGE));
        return request;
    }

    public String submit(WebUser user, IdCardType type) {
        return verificationService.submit(user.token, user.userId, submitRequest(user, type)).getJobId();
    }

    public static CopyDetectionResponse copyResponse(boolean success, boolean genuine, double score) {
        CopyDetectionResponse response = new CopyDetectionResponse();
        response.setSuccess(success);
        response.setGenuine(genuine);
        response.setRealScore(score);
        response.setSpoofType(genuine ? "NONE" : "SCREEN_CAPTURE");
        return response;
    }

    public OcrExtractResponse ocrSuccess(String detectedType, double confidence, String driverLicenseNumber) {
        OcrResultPayload payload = new OcrResultPayload();
        payload.setDetectedIdCardType(detectedType);
        payload.setName("홍길동");
        payload.setResidentRegistrationNumber("9001011234567");
        payload.setIssueDate("20210501");
        payload.setDriverLicenseNumber(driverLicenseNumber);
        payload.setConfidenceScore(confidence);
        try {
            return new OcrExtractResponse(OcrExtractResponse.SUCCESS_CODE, "OK",
                    ocrCipher.encrypt(objectMapper.writeValueAsString(payload)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public CoreEncryptedResponse coreSuccess(Object payload) {
        return new CoreEncryptedResponse(CoreEncryptedResponse.SUCCESS_CODE, "OK", damoJsonCodec.encrypt(payload));
    }

    public static final class WebUser {
        public final String userId;
        public final String token;
        public final WebClientSimulator web;

        WebUser(String userId, String token, WebClientSimulator web) {
            this.userId = userId;
            this.token = token;
            this.web = web;
        }
    }
}
