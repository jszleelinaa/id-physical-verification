package com.idverify.queue.redis;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.RedisQueueException;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Core message execution pipeline for any {@link StreamMessageHandler}:
 * deserialization -> handler invocation -> manual XACK / retry re-enqueue / DLQ routing.
 */
@Component
public class RedisStreamMessageProcessor {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamMessageProcessor.class);
    private static final TypeReference<Map<String, String>> MAP_TYPE = new TypeReference<Map<String, String>>() {
    };

    private final StringRedisTemplate redisTemplate;
    private final RedisStreamProducer producer;
    private final ObjectMapper objectMapper;
    private final RedisStreamProperties properties;

    public RedisStreamMessageProcessor(
            StringRedisTemplate redisTemplate,
            RedisStreamProducer producer,
            ObjectMapper objectMapper,
            RedisStreamProperties properties) {
        this.redisTemplate = redisTemplate;
        this.producer = producer;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public <T> void process(MapRecord<String, String, String> record, StreamMessageHandler<T> handler) {
        String streamKey = handler.getStreamKey();
        String consumerGroup = handler.getConsumerGroup();
        String recordId = record.getId().getValue();
        Map<String, String> rawFields = record.getValue();

        StreamMessage<T> streamMessage;
        try {
            streamMessage = deserialize(streamKey, recordId, rawFields, handler.getPayloadType());
        } catch (Exception ex) {
            log.error("Failed to deserialize stream record stream={} recordId={}. Routing to DLQ.",
                    streamKey, recordId, ex);
            if (publishToDeadLetter(streamKey, recordId, rawFields, "Deserialization failed: " + ex.getMessage())) {
                acknowledge(streamKey, consumerGroup, recordId);
            }
            return;
        }

        try {
            handler.handle(streamMessage);
            acknowledge(streamKey, consumerGroup, recordId);
            log.debug("Processed and ACKed stream message stream={} recordId={} messageId={}",
                    streamKey, recordId, streamMessage.getMessageId());
        } catch (RetainPendingException ex) {
            log.info("Handler retained stream record in PEL stream={} recordId={} messageId={}: {}",
                    streamKey, recordId, streamMessage.getMessageId(), ex.getMessage());
        } catch (Exception ex) {
            handleFailure(streamMessage, rawFields, handler, ex);
        }
    }

    private <T> void handleFailure(
            StreamMessage<T> message,
            Map<String, String> rawFields,
            StreamMessageHandler<T> handler,
            Throwable cause) {
        String streamKey = handler.getStreamKey();
        String consumerGroup = handler.getConsumerGroup();
        String recordId = message.getRecordId();
        int nextRetryCount = message.getRetryCount() + 1;

        boolean canRetry = handler.isRetryable(cause) && nextRetryCount <= properties.getMaxRetries();
        if (canRetry) {
            log.warn("Retryable failure processing stream={} recordId={} messageId={} retry={}/{}: {}",
                    streamKey, recordId, message.getMessageId(), nextRetryCount, properties.getMaxRetries(),
                    cause.getMessage());
            try {
                producer.publish(
                        streamKey,
                        message.getPayload(),
                        message.getHeaders(),
                        nextRetryCount,
                        message.getTraceId()
                );
            } catch (Exception publishEx) {
                log.error("Retry re-enqueue failed stream={} recordId={}; record stays pending for recovery.",
                        streamKey, recordId, publishEx);
                return;
            }
            acknowledge(streamKey, consumerGroup, recordId);
            return;
        }

        log.error("Terminal failure processing stream={} recordId={} messageId={} retryCount={}. Moving to DLQ.",
                streamKey, recordId, message.getMessageId(), message.getRetryCount(), cause);
        if (!publishToDeadLetter(streamKey, recordId, rawFields, cause.getMessage())) {
            return;
        }
        try {
            handler.onDeadLetter(message, cause);
        } catch (Exception callbackEx) {
            log.error("onDeadLetter callback failed stream={} recordId={}", streamKey, recordId, callbackEx);
        }
        acknowledge(streamKey, consumerGroup, recordId);
    }

    private boolean publishToDeadLetter(String streamKey, String recordId, Map<String, String> rawFields, String reason) {
        try {
            producer.publishToDeadLetter(streamKey, recordId, rawFields, reason);
            return true;
        } catch (Exception ex) {
            log.error("DLQ publish failed stream={} recordId={}; record stays pending and is not ACKed.",
                    streamKey, recordId, ex);
            return false;
        }
    }

    private void acknowledge(String streamKey, String consumerGroup, String recordId) {
        redisTemplate.opsForStream().acknowledge(streamKey, consumerGroup, recordId);
    }

    private <T> StreamMessage<T> deserialize(
            String streamKey,
            String recordId,
            Map<String, String> fields,
            Class<T> payloadType) {
        try {
            String messageId = fields.getOrDefault(RedisStreamFields.MESSAGE_ID, recordId);
            String payloadJson = fields.get(RedisStreamFields.PAYLOAD);
            if (payloadJson == null || payloadJson.isBlank()) {
                throw new RedisQueueException(ErrorCode.QUEUE_SERIALIZATION_FAILED, "Missing payload field in stream record.");
            }
            T payload = objectMapper.readValue(payloadJson, payloadType);

            int retryCount = parseRetryCount(fields.get(RedisStreamFields.RETRY_COUNT));
            String traceId = fields.getOrDefault(RedisStreamFields.TRACE_ID, messageId);
            Instant createdAt = parseInstant(fields.get(RedisStreamFields.CREATED_AT));
            Map<String, String> headers = parseHeaders(fields.get(RedisStreamFields.HEADERS));

            return new StreamMessage<>(
                    streamKey,
                    recordId,
                    messageId,
                    payload,
                    retryCount,
                    traceId,
                    createdAt,
                    headers
            );
        } catch (RedisQueueException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RedisQueueException(
                    ErrorCode.QUEUE_SERIALIZATION_FAILED,
                    "Failed to deserialize stream payload into " + payloadType.getName(),
                    ex);
        }
    }

    private int parseRetryCount(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private Instant parseInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.parse(raw);
        } catch (Exception ex) {
            return Instant.now();
        }
    }

    private Map<String, String> parseHeaders(String raw) throws Exception {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyMap();
        }
        return objectMapper.readValue(raw, MAP_TYPE);
    }
}
