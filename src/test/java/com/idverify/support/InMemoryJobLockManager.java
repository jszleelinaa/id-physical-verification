package com.idverify.support;

import com.idverify.verification.repository.JobLockManager;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryJobLockManager extends JobLockManager {

    private final Map<String, String> locks = new ConcurrentHashMap<>();

    public InMemoryJobLockManager() {
        super(null, null);
    }

    @Override
    public Optional<String> tryAcquire(String purpose, String jobId, Duration ttl) {
        String owner = UUID.randomUUID().toString();
        return locks.putIfAbsent(purpose + ":" + jobId, owner) == null ? Optional.of(owner) : Optional.empty();
    }

    @Override
    public void release(String purpose, String jobId, String owner) {
        locks.remove(purpose + ":" + jobId, owner);
    }

    public void expire(String purpose, String jobId) {
        locks.remove(purpose + ":" + jobId);
    }

    public boolean isLocked(String purpose, String jobId) {
        return locks.containsKey(purpose + ":" + jobId);
    }
}
