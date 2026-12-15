package com.idverify.session;

import com.idverify.common.crypto.DamoCryptoModule;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ForbiddenException;
import com.idverify.exception.UnauthorizedException;
import com.idverify.session.dto.SessionIssueResponse;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class WebSessionService {

    private final WebSessionRepository repository;
    private final SessionCipher sessionCipher;
    private final WebPublicKeyCipher publicKeyCipher;
    private final DamoCryptoModule damoCryptoModule;
    private final WebSessionProperties properties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public WebSessionService(
            WebSessionRepository repository,
            SessionCipher sessionCipher,
            WebPublicKeyCipher publicKeyCipher,
            DamoCryptoModule damoCryptoModule,
            WebSessionProperties properties) {
        this(repository, sessionCipher, publicKeyCipher, damoCryptoModule, properties, Clock.systemUTC());
    }

    public WebSessionService(
            WebSessionRepository repository,
            SessionCipher sessionCipher,
            WebPublicKeyCipher publicKeyCipher,
            DamoCryptoModule damoCryptoModule,
            WebSessionProperties properties,
            Clock clock) {
        this.repository = repository;
        this.sessionCipher = sessionCipher;
        this.publicKeyCipher = publicKeyCipher;
        this.damoCryptoModule = damoCryptoModule;
        this.properties = properties;
        this.clock = clock;
    }

    public SessionIssueResponse issue(String userId, String webPublicKey) {
        RSAPublicKey publicKey = publicKeyCipher.parse(webPublicKey);
        byte[] sessionKey = sessionCipher.generateKey();
        byte[] wrappedKey = publicKeyCipher.wrap(publicKey, sessionKey);

        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.getTtl());
        String token = newToken();
        String protectedKey = damoCryptoModule.encrypt(Base64.getEncoder().encodeToString(sessionKey));
        repository.save(token, new WebSession(userId, protectedKey, now, expiresAt), properties.getTtl());

        return new SessionIssueResponse(token, Base64.getEncoder().encodeToString(wrappedKey), expiresAt);
    }

    public Optional<ActiveSession> findSession(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return repository.find(token)
                .map(session -> new ActiveSession(token, session.getUserId(),
                        Base64.getDecoder().decode(damoCryptoModule.decrypt(session.getEncryptedSessionKey()))));
    }

    /**
     * Resolves the session for {@code token} and requires it to belong to {@code userId}.
     * Missing/expired token -> 401, different user -> 403.
     */
    public ActiveSession requireSessionForUser(String token, String userId) {
        ActiveSession session = findSession(token)
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.SESSION_INVALID));
        if (!session.getUserId().equals(userId)) {
            throw new ForbiddenException(ErrorCode.SESSION_USER_MISMATCH);
        }
        return session;
    }

    public EncryptedPayload encrypt(ActiveSession session, byte[] plain) {
        return sessionCipher.encrypt(session.sessionKey(), plain);
    }

    public byte[] decrypt(ActiveSession session, EncryptedPayload payload) {
        return sessionCipher.decrypt(session.sessionKey(), payload);
    }

    private String newToken() {
        byte[] bytes = new byte[Math.max(32, properties.getTokenBytes())];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
