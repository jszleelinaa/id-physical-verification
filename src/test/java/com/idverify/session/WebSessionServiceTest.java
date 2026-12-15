package com.idverify.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.idverify.common.crypto.DamoCryptoModuleStub;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ForbiddenException;
import com.idverify.exception.InvalidRequestException;
import com.idverify.exception.PayloadDecryptionException;
import com.idverify.exception.UnauthorizedException;
import com.idverify.session.dto.SessionIssueResponse;
import com.idverify.support.InMemoryWebSessionRepository;
import com.idverify.support.WebClientSimulator;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WebSessionServiceTest {

    private InMemoryWebSessionRepository repository;
    private WebSessionService service;

    @BeforeEach
    void setUp() {
        WebSessionProperties properties = new WebSessionProperties();
        repository = new InMemoryWebSessionRepository();
        service = new WebSessionService(repository, new SessionCipher(), new WebPublicKeyCipher(properties),
                new DamoCryptoModuleStub(), properties, Clock.systemUTC());
    }

    @Test
    void sessionKeyRoundTripsBetweenWebAndAp() {
        WebClientSimulator web = new WebClientSimulator(2048);

        SessionIssueResponse issued = service.issue("user-1", web.publicKeyBase64());
        web.acceptWrappedSessionKey(issued.getEncryptedSessionKey());

        assertThat(web.sessionKey()).hasSize(32);
        assertThat(Base64.getUrlDecoder().decode(issued.getToken())).hasSizeGreaterThanOrEqualTo(32);
        assertThat(issued.getExpiresAt()).isNotNull();

        ActiveSession session = service.requireSessionForUser(issued.getToken(), "user-1");
        byte[] decrypted = service.decrypt(session, web.encrypt("hello-ap"));
        assertThat(new String(decrypted, StandardCharsets.UTF_8)).isEqualTo("hello-ap");

        EncryptedPayload toWeb = service.encrypt(session, "hello-web".getBytes(StandardCharsets.UTF_8));
        assertThat(Base64.getDecoder().decode(toWeb.getIv())).hasSize(12);
        assertThat(web.decryptToString(toWeb)).isEqualTo("hello-web");
    }

    @Test
    void storedSessionKeyIsDamoProtected() {
        WebClientSimulator web = new WebClientSimulator(2048);
        SessionIssueResponse issued = service.issue("user-1", web.publicKeyBase64());
        web.acceptWrappedSessionKey(issued.getEncryptedSessionKey());

        WebSession stored = repository.all().get(issued.getToken());
        assertThat(stored.getUserId()).isEqualTo("user-1");
        assertThat(stored.getEncryptedSessionKey())
                .startsWith("DAMO_STUB:")
                .doesNotContain(Base64.getEncoder().encodeToString(web.sessionKey()));
    }

    @Test
    void rejectsWeakOrMalformedPublicKeys() {
        WebClientSimulator weak = new WebClientSimulator(1024);

        assertThatThrownBy(() -> service.issue("user-1", weak.publicKeyBase64()))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(ex -> ((InvalidRequestException) ex).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_WEB_PUBLIC_KEY);
        assertThatThrownBy(() -> service.issue("user-1", "not-a-key"))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void missingTokenIsUnauthorizedAndOtherUserIsForbidden() {
        WebClientSimulator web = new WebClientSimulator(2048);
        SessionIssueResponse issued = service.issue("user-1", web.publicKeyBase64());

        assertThatThrownBy(() -> service.requireSessionForUser(null, "user-1"))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> service.requireSessionForUser("unknown", "user-1"))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> service.requireSessionForUser(issued.getToken(), "user-2"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void tamperedCipherTextFailsIntegrityCheck() {
        WebClientSimulator web = new WebClientSimulator(2048);
        SessionIssueResponse issued = service.issue("user-1", web.publicKeyBase64());
        web.acceptWrappedSessionKey(issued.getEncryptedSessionKey());
        ActiveSession session = service.requireSessionForUser(issued.getToken(), "user-1");

        EncryptedPayload payload = web.encrypt("payload");
        byte[] cipherText = Base64.getDecoder().decode(payload.getCipherText());
        cipherText[0] ^= 0x01;
        EncryptedPayload tampered = new EncryptedPayload(payload.getIv(), Base64.getEncoder().encodeToString(cipherText));

        assertThatThrownBy(() -> service.decrypt(session, tampered)).isInstanceOf(PayloadDecryptionException.class);
    }
}
