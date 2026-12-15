package com.idverify.queue.redis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.RedisQueueException;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Generic Redis Stream producer decoupled from any specific business domain.
 */
@Component
public class RedisStreamProducer {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamProducer.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final RedisStreamProperties properties;

    public RedisStreamProducer(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            RedisStreamProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public <T> String publish(String streamKey, T payload) {
        return publish(streamKey, payload, Collections.emptyMap(), 0, UUID.randomUUID().toString());
    }

    public <T> String publish(String streamKey, T payload, String traceId) {
        return publish(streamKey, payload, Collections.emptyMap(), 0, traceId);
    }

    public <T> String publish(
            String streamKey,
            T payload,
            Map<String, String> headers,
            int retryCount,
            String traceId) {
        validateStreamKey(streamKey);
        if (payload == null) {
            throw new RedisQueueException(ErrorCode.QUEUE_PUBLISH_FAILED, "Stream message payload must not be null.");
        }

        String messageId = UUID.randomUUID().toString();
        String effectiveTraceId = (traceId != null && !traceId.isBlank()) ? traceId : messageId;

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(RedisStreamFields.MESSAGE_ID, messageId);
        fields.put(RedisStreamFields.PAYLOAD, serializeJson(payload));
        fields.put(RedisStreamFields.PAYLOAD_TYPE, payload.getClass().getName());
        fields.put(RedisStreamFields.RETRY_COUNT, String.valueOf(Math.max(0, retryCount)));
        fields.put(RedisStreamFields.TRACE_ID, effectiveTraceId);
        fields.put(RedisStreamFields.CREATED_AT, Instant.now().toString());
        fields.put(RedisStreamFields.HEADERS, serializeJson(headers != null ? headers : Collections.emptyMap()));

        return addRecordWithTrim(streamKey, fields);
    }

    public String publishToDeadLetter(
            String sourceStreamKey,
            String sourceRecordId,
            Map<String, String> originalFields,
            String errorReason) {
        validateStreamKey(sourceStreamKey);
        String dlqKey = sourceStreamKey + properties.getDlqSuffix();

        Map<String, String> dlqFields = new LinkedHashMap<>();
        if (originalFields != null) {
            dlqFields.putAll(originalFields);
        }
        dlqFields.put(RedisStreamFields.SOURCE_STREAM, sourceStreamKey);
        dlqFields.put(RedisStreamFields.SOURCE_RECORD_ID, sourceRecordId != null ? sourceRecordId : "");
        dlqFields.put(RedisStreamFields.ERROR_REASON, errorReason != null ? errorReason : "Unknown error");
        dlqFields.put(RedisStreamFields.CREATED_AT, Instant.now().toString());

        String dlqRecordId = addRecordWithTrim(dlqKey, dlqFields);
        log.warn("Published failed message to DLQ stream={} dlqRecordId={} sourceStream={} sourceRecordId={}",
                dlqKey, dlqRecordId, sourceStreamKey, sourceRecordId);
        return dlqRecordId;
    }

    private String addRecordWithTrim(String streamKey, Map<String, String> fields) {
        try {
            RecordId recordId = redisTemplate.opsForStream()
                    .add(StreamRecords.mapBacked(fields).withStreamKey(streamKey));
            if (recordId == null) {
                throw new RedisQueueException(
                        ErrorCode.QUEUE_PUBLISH_FAILED,
                        "Redis XADD returned null recordId for stream: " + streamKey);
            }
            if (properties.getMaxLen() > 0) {
                redisTemplate.opsForStream()
                        .trim(streamKey, properties.getMaxLen(), properties.isApproximateTrimming());
            }
            log.debug("Published stream record stream={} recordId={} messageId={}",
                    streamKey, recordId.getValue(), fields.get(RedisStreamFields.MESSAGE_ID));
            return recordId.getValue();
        } catch (RedisQueueException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RedisQueueException(
                    ErrorCode.QUEUE_PUBLISH_FAILED,
                    "Failed to publish message to Redis Stream: " + streamKey,
                    ex);
        }
    }

    private String serializeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(
                    ErrorCode.QUEUE_SERIALIZATION_FAILED,
                    "Failed to serialize object for Redis Stream.",
                    ex);
        }
    }

    private void validateStreamKey(String streamKey) {
        if (streamKey == null || streamKey.isBlank()) {
            throw new RedisQueueException(ErrorCode.QUEUE_PUBLISH_FAILED, "Stream key must not be blank.");
        }
    }
}
