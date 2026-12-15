package com.idverify.verification.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.idverify.config.JacksonConfig;
import com.idverify.session.EncryptedPayload;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.VerificationStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Runs the Lua CAS / lock scripts against a real Redis. Opt-in: set REDIS_IT_PORT (host defaults to localhost).
 */
@EnabledIfEnvironmentVariable(named = "REDIS_IT_PORT", matches = "\\d+")
class RedisScriptsIntegrationTest {

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;
    private static IdVerificationProperties properties;
    private static IdVerificationStateRepository repository;
    private static JobLockManager lockManager;
    private static ReconciliationRegistry registry;

    @BeforeAll
    static void connect() {
        String host = System.getenv().getOrDefault("REDIS_IT_HOST", "localhost");
        int port = Integer.parseInt(System.getenv("REDIS_IT_PORT"));
        connectionFactory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        properties = new IdVerificationProperties();
        properties.getStorage().setStateKeyPrefix("it:" + UUID.randomUUID() + ":state:");
        properties.getLock().setKeyPrefix("it:" + UUID.randomUUID() + ":lock:");
        repository = new IdVerificationStateRepository(redisTemplate, new JacksonConfig().objectMapper(), properties,
                Clock.systemUTC());
        lockManager = new JobLockManager(redisTemplate, properties);
        registry = new ReconciliationRegistry(redisTemplate);
    }

    @AfterAll
    static void disconnect() {
        connectionFactory.destroy();
    }

    @Test
    void casAppliesOnceAndRejectsStaleWriters() {
        IdVerificationRecord record = newRecord();
        assertThat(repository.create(record)).isTrue();
        assertThat(repository.create(record)).as("SET NX").isFalse();

        Optional<IdVerificationRecord> first = repository.transition(record, VerificationStatus.COPY_CHECK_IN_PROGRESS,
                r -> r.setNextAction(NextAction.WAIT));
        Optional<IdVerificationRecord> second = repository.transition(record, VerificationStatus.FAILED, r -> { });

        assertThat(first).isPresent();
        assertThat(second).isEmpty();
        IdVerificationRecord stored = repository.find(record.getJobId()).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_IN_PROGRESS);
        assertThat(stored.getVersion()).isEqualTo(1);

        Optional<IdVerificationRecord> updated = repository.update(stored, r -> r.setCopyCheckReconcileAttempts(3));
        assertThat(updated).isPresent();
        assertThat(repository.find(record.getJobId()).orElseThrow().getVersion()).isEqualTo(2);

        Long ttlMs = redisTemplate.getExpire(properties.getStorage().getStateKeyPrefix() + record.getJobId(),
                java.util.concurrent.TimeUnit.MILLISECONDS);
        assertThat(ttlMs).isPositive().isLessThanOrEqualTo(properties.getStorage().getStateTtl().toMillis());
    }

    @Test
    void casOnMissingKeyFails() {
        IdVerificationRecord ghost = newRecord();
        assertThat(repository.transition(ghost, VerificationStatus.COPY_CHECK_IN_PROGRESS, r -> { })).isEmpty();
        assertThat(repository.find(ghost.getJobId())).isEmpty();
    }

    @Test
    void lockIsExclusiveAndReleasedOnlyByOwner() {
        String jobId = UUID.randomUUID().toString();
        Optional<String> owner = lockManager.tryAcquire("ocr", jobId, Duration.ofSeconds(5));
        assertThat(owner).isPresent();
        assertThat(lockManager.tryAcquire("ocr", jobId, Duration.ofSeconds(5))).isEmpty();

        lockManager.release("ocr", jobId, "someone-else");
        assertThat(lockManager.tryAcquire("ocr", jobId, Duration.ofSeconds(5))).isEmpty();

        lockManager.release("ocr", jobId, owner.get());
        assertThat(lockManager.tryAcquire("ocr", jobId, Duration.ofSeconds(5))).isPresent();
    }

    @Test
    void imageAndRegistryRoundTrip() {
        String jobId = UUID.randomUUID().toString();
        repository.saveImage(jobId, new EncryptedPayload("aXY=", "Y3Q="));
        assertThat(repository.findImage(jobId)).get().extracting(EncryptedPayload::getCipherText).isEqualTo("Y3Q=");
        repository.deleteImage(jobId);
        assertThat(repository.findImage(jobId)).isEmpty();

        String key = "it:" + UUID.randomUUID() + ":reconcile";
        Instant now = Instant.now();
        registry.schedule(key, "due", now.minusSeconds(1));
        registry.schedule(key, "later", now.plusSeconds(60));
        assertThat(registry.findDue(key, now, 10)).containsExactly("due");
        registry.remove(key, "due");
        assertThat(registry.findDue(key, now, 10)).isEmpty();
        redisTemplate.delete(key);
    }

    private static IdVerificationRecord newRecord() {
        IdVerificationRecord record = new IdVerificationRecord();
        record.setJobId("IDV-" + UUID.randomUUID());
        record.setStatus(VerificationStatus.RECEIVED);
        record.setNextAction(NextAction.WAIT);
        record.setCreatedAt(Instant.now());
        return record;
    }
}
