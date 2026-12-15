package com.idverify.verification.repository;

import com.idverify.verification.config.IdVerificationProperties;
import java.time.Duration;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Short-lived per-job locks ({@code SET NX PX}) that are released only by their owner.
 */
@Component
public class JobLockManager {

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end return 0",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final IdVerificationProperties properties;

    public JobLockManager(StringRedisTemplate redisTemplate, IdVerificationProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    /**
     * @param purpose lock namespace, e.g. {@code ocr} -> {@code id-verify:lock:ocr:{jobId}}
     * @return owner token when acquired
     */
    public Optional<String> tryAcquire(String purpose, String jobId, Duration ttl) {
        String owner = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key(purpose, jobId), owner, ttl);
        return Boolean.TRUE.equals(acquired) ? Optional.of(owner) : Optional.empty();
    }

    public void release(String purpose, String jobId, String owner) {
        redisTemplate.execute(RELEASE_SCRIPT, Collections.singletonList(key(purpose, jobId)), owner);
    }

    private String key(String purpose, String jobId) {
        return properties.getLock().getKeyPrefix() + purpose + ":" + jobId;
    }
}
