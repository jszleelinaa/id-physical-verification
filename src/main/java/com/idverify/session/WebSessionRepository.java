package com.idverify.session;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.RedisQueueException;
import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Session store on the Redis master: {@code id-verify:session:{token}}.
 */
@Component
public class WebSessionRepository {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final WebSessionProperties properties;

    public WebSessionRepository(StringRedisTemplate redisTemplate, ObjectMapper objectMapper, WebSessionProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void save(String token, WebSession session, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key(token), objectMapper.writeValueAsString(session), ttl);
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(ErrorCode.QUEUE_SERIALIZATION_FAILED, "Failed to serialize web session.", ex);
        }
    }

    public Optional<WebSession> find(String token) {
        String json = redisTemplate.opsForValue().get(key(token));
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, WebSession.class));
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(ErrorCode.QUEUE_SERIALIZATION_FAILED, "Failed to deserialize web session.", ex);
        }
    }

    private String key(String token) {
        return properties.getKeyPrefix() + token;
    }
}
