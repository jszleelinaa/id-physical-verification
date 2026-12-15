package com.idverify.support;

import com.idverify.verification.repository.ReconciliationRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class InMemoryReconciliationRegistry extends ReconciliationRegistry {

    private final Map<String, Map<String, Instant>> registries = new ConcurrentHashMap<>();

    public InMemoryReconciliationRegistry() {
        super(null);
    }

    @Override
    public void schedule(String registryKey, String jobId, Instant dueAt) {
        registries.computeIfAbsent(registryKey, k -> new ConcurrentHashMap<>()).put(jobId, dueAt);
    }

    @Override
    public void remove(String registryKey, String jobId) {
        registries.getOrDefault(registryKey, new ConcurrentHashMap<>()).remove(jobId);
    }

    @Override
    public Optional<Instant> dueAt(String registryKey, String jobId) {
        return Optional.ofNullable(registries.getOrDefault(registryKey, new ConcurrentHashMap<>()).get(jobId));
    }

    @Override
    public List<String> findDue(String registryKey, Instant now, int limit) {
        return registries.getOrDefault(registryKey, new ConcurrentHashMap<>()).entrySet().stream()
                .filter(e -> !e.getValue().isAfter(now))
                .sorted(Map.Entry.comparingByValue())
                .limit(limit)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    public boolean contains(String registryKey, String jobId) {
        return dueAt(registryKey, jobId).isPresent();
    }
}
