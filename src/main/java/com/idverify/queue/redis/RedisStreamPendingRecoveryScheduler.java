package com.idverify.queue.redis;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically scans Pending Entry Lists (PEL) across registered streams and reclaims
 * idle unacknowledged messages left behind by crashed or restarted pods.
 */
@Component
@ConditionalOnProperty(prefix = "redis.stream", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedisStreamPendingRecoveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamPendingRecoveryScheduler.class);

    private final StringRedisTemplate redisTemplate;
    private final RedisStreamProperties properties;
    private final RedisStreamMessageProcessor messageProcessor;
    private final RedisStreamConsumerManager consumerManager;
    private final List<StreamMessageHandler<?>> handlers;

    public RedisStreamPendingRecoveryScheduler(
            StringRedisTemplate redisTemplate,
            RedisStreamProperties properties,
            RedisStreamMessageProcessor messageProcessor,
            RedisStreamConsumerManager consumerManager,
            List<StreamMessageHandler<?>> handlers) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.messageProcessor = messageProcessor;
        this.consumerManager = consumerManager;
        this.handlers = handlers != null ? handlers : Collections.emptyList();
    }

    @Scheduled(fixedDelayString = "${redis.stream.pel-recovery.fixed-delay-ms:30000}")
    public void recoverPendingMessages() {
        if (!properties.getPelRecovery().isEnabled() || !consumerManager.isRunning()) {
            return;
        }
        for (StreamMessageHandler<?> handler : handlers) {
            if (!handler.isEnabled()) {
                continue;
            }
            recoverForHandler(handler);
        }
    }

    private <T> void recoverForHandler(StreamMessageHandler<T> handler) {
        String streamKey = handler.getStreamKey();
        String group = handler.getConsumerGroup();
        RedisStreamProperties.PelRecovery pelProps = properties.getPelRecovery();

        try {
            PendingMessages pendingMessages = redisTemplate.opsForStream()
                    .pending(streamKey, group, Range.unbounded(), pelProps.getBatchSize());
            if (pendingMessages == null || pendingMessages.isEmpty()) {
                return;
            }

            List<RecordId> staleRecordIds = pendingMessages.stream()
                    .filter(pm -> pm.getElapsedTimeSinceLastDelivery().compareTo(pelProps.getMinIdleTime()) >= 0)
                    .map(PendingMessage::getId)
                    .collect(Collectors.toList());

            if (staleRecordIds.isEmpty()) {
                return;
            }

            List<MapRecord<String, Object, Object>> claimedRecords = redisTemplate.opsForStream().claim(
                    streamKey,
                    group,
                    consumerManager.getConsumerName(),
                    pelProps.getMinIdleTime(),
                    staleRecordIds.toArray(new RecordId[0])
            );

            if (claimedRecords == null || claimedRecords.isEmpty()) {
                return;
            }

            log.warn("Reclaimed {} stale pending message(s) from stream={} group={}",
                    claimedRecords.size(), streamKey, group);

            for (MapRecord<String, Object, Object> claimed : claimedRecords) {
                MapRecord<String, String, String> stringRecord = toStringRecord(claimed);
                messageProcessor.process(stringRecord, handler);
            }
        } catch (Exception ex) {
            log.warn("PEL recovery check failed for stream={} group={}: {}", streamKey, group, ex.getMessage());
        }
    }

    private MapRecord<String, String, String> toStringRecord(MapRecord<String, Object, Object> raw) {
        java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
        raw.getValue().forEach((k, v) -> values.put(String.valueOf(k), v != null ? String.valueOf(v) : null));
        return MapRecord.create(raw.getStream(), values).withId(raw.getId());
    }
}
