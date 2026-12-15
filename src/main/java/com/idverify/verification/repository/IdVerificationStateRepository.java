package com.idverify.verification.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.RedisQueueException;
import com.idverify.session.EncryptedPayload;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.StateTransitions;
import com.idverify.verification.domain.VerificationStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Collections;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Job state and temporary image storage on the Redis master.
 * <p>
 * Every state change goes through an atomic compare-and-set (Lua) on {@code status} + {@code version}, validated
 * against {@link StateTransitions}, and refreshes the state TTL.
 */
@Component
public class IdVerificationStateRepository {

    static final String CAS_SCRIPT_SOURCE =
            "local current = redis.call('GET', KEYS[1])\n"
            + "if not current then return -1 end\n"
            + "local decoded = cjson.decode(current)\n"
            + "if decoded['status'] ~= ARGV[1] or tostring(decoded['version']) ~= ARGV[2] then return 0 end\n"
            + "redis.call('SET', KEYS[1], ARGV[3], 'PX', ARGV[4])\n"
            + "return 1";

    private static final DefaultRedisScript<Long> CAS_SCRIPT = new DefaultRedisScript<>(CAS_SCRIPT_SOURCE, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final IdVerificationProperties properties;
    private final Clock clock;

    public IdVerificationStateRepository(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            IdVerificationProperties properties,
            Clock clock) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Stores a brand-new record; fails if the job id already exists.
     */
    public boolean create(IdVerificationRecord record) {
        Boolean created = redisTemplate.opsForValue().setIfAbsent(
                stateKey(record.getJobId()), toJson(record), properties.getStorage().getStateTtl());
        return Boolean.TRUE.equals(created);
    }

    /**
     * Binds a client-supplied transaction id (the external idempotency key) to one job.
     */
    public boolean reserveTransactionId(String transactionId, String jobId) {
        Boolean reserved = redisTemplate.opsForValue().setIfAbsent(
                properties.getStorage().getTransactionKeyPrefix() + transactionId, jobId,
                properties.getStorage().getStateTtl());
        return Boolean.TRUE.equals(reserved);
    }

    public Optional<IdVerificationRecord> find(String jobId) {
        String json = redisTemplate.opsForValue().get(stateKey(jobId));
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(fromJson(json));
    }

    /**
     * Moves {@code current} to {@code target} if the stored record still has the same status and version.
     *
     * @return the stored record, or empty when another writer changed the job first (or it expired)
     * @throws IllegalStateException if the transition is not in {@link StateTransitions}
     */
    public Optional<IdVerificationRecord> transition(
            IdVerificationRecord current,
            VerificationStatus target,
            Consumer<IdVerificationRecord> mutation) {
        if (!StateTransitions.isAllowed(current.getStatus(), target)) {
            throw new IllegalStateException("Transition " + current.getStatus() + " -> " + target + " is not allowed.");
        }
        IdVerificationRecord next = prepareNext(current, mutation);
        next.setStatus(target);
        next.setStatusChangedAt(next.getUpdatedAt());
        return compareAndSwap(current, next) ? Optional.of(next) : Optional.empty();
    }

    /**
     * Field-only update guarded by the same CAS (status unchanged).
     */
    public Optional<IdVerificationRecord> update(IdVerificationRecord current, Consumer<IdVerificationRecord> mutation) {
        IdVerificationRecord next = prepareNext(current, mutation);
        next.setStatus(current.getStatus());
        return compareAndSwap(current, next) ? Optional.of(next) : Optional.empty();
    }

    protected boolean compareAndSwap(IdVerificationRecord expected, IdVerificationRecord next) {
        Long result = redisTemplate.execute(
                CAS_SCRIPT,
                Collections.singletonList(stateKey(expected.getJobId())),
                expected.getStatus().name(),
                String.valueOf(expected.getVersion()),
                toJson(next),
                String.valueOf(properties.getStorage().getStateTtl().toMillis()));
        return result != null && result == 1L;
    }

    public void saveImage(String jobId, EncryptedPayload encryptedImage) {
        redisTemplate.opsForValue().set(imageKey(jobId), writeJson(encryptedImage), properties.getStorage().getImageTtl());
    }

    public Optional<EncryptedPayload> findImage(String jobId) {
        String json = redisTemplate.opsForValue().get(imageKey(jobId));
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, EncryptedPayload.class));
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(ErrorCode.QUEUE_SERIALIZATION_FAILED, "Failed to read stored image for " + jobId, ex);
        }
    }

    public void deleteImage(String jobId) {
        redisTemplate.delete(imageKey(jobId));
    }

    protected IdVerificationRecord prepareNext(IdVerificationRecord current, Consumer<IdVerificationRecord> mutation) {
        IdVerificationRecord next = objectMapper.convertValue(current, IdVerificationRecord.class);
        mutation.accept(next);
        next.setJobId(current.getJobId());
        next.setVersion(current.getVersion() + 1);
        next.setUpdatedAt(now());
        return next;
    }

    protected Instant now() {
        return clock.instant();
    }

    protected String toJson(IdVerificationRecord record) {
        return writeJson(record);
    }

    protected IdVerificationRecord fromJson(String json) {
        try {
            return objectMapper.readValue(json, IdVerificationRecord.class);
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(ErrorCode.QUEUE_SERIALIZATION_FAILED, "Failed to deserialize job state.", ex);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(ErrorCode.QUEUE_SERIALIZATION_FAILED, "Failed to serialize job state.", ex);
        }
    }

    private String stateKey(String jobId) {
        return properties.getStorage().getStateKeyPrefix() + jobId;
    }

    private String imageKey(String jobId) {
        return properties.getStorage().getImageKeyPrefix() + jobId;
    }
}
