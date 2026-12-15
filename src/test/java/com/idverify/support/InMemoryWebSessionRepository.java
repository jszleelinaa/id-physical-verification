package com.idverify.support;

import com.idverify.session.WebSession;
import com.idverify.session.WebSessionRepository;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryWebSessionRepository extends WebSessionRepository {

    private final Map<String, WebSession> sessions = new ConcurrentHashMap<>();

    public InMemoryWebSessionRepository() {
        super(null, null, null);
    }

    @Override
    public void save(String token, WebSession session, Duration ttl) {
        sessions.put(token, session);
    }

    @Override
    public Optional<WebSession> find(String token) {
        return Optional.ofNullable(sessions.get(token));
    }

    public Map<String, WebSession> all() {
        return sessions;
    }

    public void expire(String token) {
        sessions.remove(token);
    }
}
