package com.idverify.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.session.EncryptedPayload;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.repository.IdVerificationStateRepository;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Same CAS semantics as the Lua script (status + version), backed by JSON strings in memory.
 */
public class InMemoryIdVerificationStateRepository extends IdVerificationStateRepository {

    private final Map<String, String> states = new ConcurrentHashMap<>();
    private final Map<String, EncryptedPayload> images = new ConcurrentHashMap<>();

    public InMemoryIdVerificationStateRepository(ObjectMapper objectMapper, IdVerificationProperties properties, Clock clock) {
        super(null, objectMapper, properties, clock);
    }

    @Override
    public boolean create(IdVerificationRecord record) {
        return states.putIfAbsent(record.getJobId(), toJson(record)) == null;
    }

    private final Map<String, String> transactions = new ConcurrentHashMap<>();

    @Override
    public boolean reserveTransactionId(String transactionId, String jobId) {
        return transactions.putIfAbsent(transactionId, jobId) == null;
    }

    @Override
    public Optional<IdVerificationRecord> find(String jobId) {
        return Optional.ofNullable(states.get(jobId)).map(this::fromJson);
    }

    @Override
    protected synchronized boolean compareAndSwap(IdVerificationRecord expected, IdVerificationRecord next) {
        String stored = states.get(expected.getJobId());
        if (stored == null) {
            return false;
        }
        IdVerificationRecord current = fromJson(stored);
        if (current.getStatus() != expected.getStatus() || current.getVersion() != expected.getVersion()) {
            return false;
        }
        states.put(expected.getJobId(), toJson(next));
        return true;
    }

    @Override
    public void saveImage(String jobId, EncryptedPayload encryptedImage) {
        images.put(jobId, encryptedImage);
    }

    @Override
    public Optional<EncryptedPayload> findImage(String jobId) {
        return Optional.ofNullable(images.get(jobId));
    }

    @Override
    public void deleteImage(String jobId) {
        images.remove(jobId);
    }

    public IdVerificationRecord get(String jobId) {
        return find(jobId).orElseThrow(() -> new AssertionError("missing job " + jobId));
    }

    public java.util.Set<String> jobIds() {
        return states.keySet();
    }

    public String rawJson(String jobId) {
        return states.get(jobId);
    }

    public boolean hasImage(String jobId) {
        return images.containsKey(jobId);
    }
}
