package com.idverify.verification.repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Sorted-set registry of jobs whose external outcome must be reconciled. Score = epoch millis when the job is
 * next due for reconciliation.
 */
@Component
public class ReconciliationRegistry {

    private final StringRedisTemplate redisTemplate;

    public ReconciliationRegistry(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void schedule(String registryKey, String jobId, Instant dueAt) {
        redisTemplate.opsForZSet().add(registryKey, jobId, dueAt.toEpochMilli());
    }

    public void remove(String registryKey, String jobId) {
        redisTemplate.opsForZSet().remove(registryKey, jobId);
    }

    public Optional<Instant> dueAt(String registryKey, String jobId) {
        Double score = redisTemplate.opsForZSet().score(registryKey, jobId);
        return score == null ? Optional.empty() : Optional.of(Instant.ofEpochMilli(score.longValue()));
    }

    public List<String> findDue(String registryKey, Instant now, int limit) {
        Set<String> due = redisTemplate.opsForZSet().rangeByScore(registryKey, 0, now.toEpochMilli(), 0, limit);
        return due == null ? Collections.emptyList() : new ArrayList<>(due);
    }
}
