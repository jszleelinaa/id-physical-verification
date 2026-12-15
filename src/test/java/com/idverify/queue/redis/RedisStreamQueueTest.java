package com.idverify.queue.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.config.JacksonConfig;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisStreamQueueTest {

    private StringRedisTemplate redisTemplate;
    private StreamOperations<String, Object, Object> streamOperations;
    private ObjectMapper objectMapper;
    private RedisStreamProperties properties;
    private RedisStreamProducer producer;
    private RedisStreamMessageProcessor processor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        streamOperations = mock(StreamOperations.class);
        when(redisTemplate.opsForStream()).thenReturn(streamOperations);

        objectMapper = new JacksonConfig().objectMapper();
        properties = new RedisStreamProperties();
        properties.setMaxRetries(2);
        properties.setMaxLen(1000L);
        properties.setDlqSuffix(":dlq");

        producer = new RedisStreamProducer(redisTemplate, objectMapper, properties);
        processor = new RedisStreamMessageProcessor(redisTemplate, producer, objectMapper, properties);
    }

    @Test
    void producerPublishesGenericPayloadAndTrimsStream() {
        when(streamOperations.add(any(MapRecord.class))).thenReturn(RecordId.of("1700000000000-0"));

        String recordId = producer.publish("stream:generic:events", new SampleGenericEvent("ORD-1", 5000));

        assertThat(recordId).isEqualTo("1700000000000-0");
        verify(streamOperations).add(any(MapRecord.class));
        verify(streamOperations).trim("stream:generic:events", 1000L, true);
    }

    @Test
    void processorHandlesGenericPayloadAndAcksOnSuccess() throws Exception {
        AtomicReference<SampleGenericEvent> received = new AtomicReference<>();
        StreamMessageHandler<SampleGenericEvent> handler = new StreamMessageHandler<SampleGenericEvent>() {
            @Override
            public String getStreamKey() {
                return "stream:generic:events";
            }

            @Override
            public String getConsumerGroup() {
                return "generic-workers";
            }

            @Override
            public Class<SampleGenericEvent> getPayloadType() {
                return SampleGenericEvent.class;
            }

            @Override
            public void handle(StreamMessage<SampleGenericEvent> message) {
                received.set(message.getPayload());
            }
        };

        MapRecord<String, String, String> record = createRecord(
                "stream:generic:events", "1700000000001-0", new SampleGenericEvent("ORD-2", 9900), 0);

        processor.process(record, handler);

        assertThat(received.get()).isNotNull();
        assertThat(received.get().getEventId()).isEqualTo("ORD-2");
        assertThat(received.get().getAmount()).isEqualTo(9900);
        verify(streamOperations).acknowledge("stream:generic:events", "generic-workers", "1700000000001-0");
        verify(streamOperations, never()).add(any(MapRecord.class));
    }

    @Test
    void processorReEnqueuesWhenRetryableAndUnderMaxRetries() throws Exception {
        when(streamOperations.add(any(MapRecord.class))).thenReturn(RecordId.of("1700000000002-0"));

        StreamMessageHandler<SampleGenericEvent> handler = new StreamMessageHandler<SampleGenericEvent>() {
            @Override
            public String getStreamKey() {
                return "stream:generic:events";
            }

            @Override
            public String getConsumerGroup() {
                return "generic-workers";
            }

            @Override
            public Class<SampleGenericEvent> getPayloadType() {
                return SampleGenericEvent.class;
            }

            @Override
            public void handle(StreamMessage<SampleGenericEvent> message) {
                throw new IllegalStateException("Transient network hiccup");
            }

            @Override
            public boolean isRetryable(Throwable cause) {
                return true;
            }
        };

        MapRecord<String, String, String> record = createRecord(
                "stream:generic:events", "1700000000001-0", new SampleGenericEvent("ORD-3", 100), 0);

        processor.process(record, handler);

        verify(streamOperations).add(any(MapRecord.class));
        verify(streamOperations).trim(eq("stream:generic:events"), anyLong(), anyBoolean());
        verify(streamOperations).acknowledge("stream:generic:events", "generic-workers", "1700000000001-0");
    }

    @Test
    void processorRoutesToDeadLetterWhenRetriesExhausted() throws Exception {
        when(streamOperations.add(any(MapRecord.class))).thenReturn(RecordId.of("1700000000009-0"));
        AtomicReference<String> dlqEventId = new AtomicReference<>();

        StreamMessageHandler<SampleGenericEvent> handler = new StreamMessageHandler<SampleGenericEvent>() {
            @Override
            public String getStreamKey() {
                return "stream:generic:events";
            }

            @Override
            public String getConsumerGroup() {
                return "generic-workers";
            }

            @Override
            public Class<SampleGenericEvent> getPayloadType() {
                return SampleGenericEvent.class;
            }

            @Override
            public void handle(StreamMessage<SampleGenericEvent> message) {
                throw new IllegalStateException("Still failing");
            }

            @Override
            public boolean isRetryable(Throwable cause) {
                return true;
            }

            @Override
            public void onDeadLetter(StreamMessage<SampleGenericEvent> message, Throwable cause) {
                dlqEventId.set(message.getPayload().getEventId());
            }
        };

        MapRecord<String, String, String> record = createRecord(
                "stream:generic:events", "1700000000005-0", new SampleGenericEvent("ORD-4", 777), 2);

        processor.process(record, handler);

        assertThat(dlqEventId.get()).isEqualTo("ORD-4");
        verify(streamOperations).trim(eq("stream:generic:events:dlq"), anyLong(), anyBoolean());
        verify(streamOperations).acknowledge("stream:generic:events", "generic-workers", "1700000000005-0");
    }

    @Test
    void retainPendingLeavesRecordInPelWithoutAckReEnqueueOrDeadLetter() throws Exception {
        AtomicReference<String> dlqEventId = new AtomicReference<>();
        StreamMessageHandler<SampleGenericEvent> handler = failingHandler(
                new RetainPendingException("outcome unknown"), dlqEventId);

        processor.process(createRecord(
                "stream:generic:events", "1700000000010-0", new SampleGenericEvent("ORD-5", 1), 0), handler);

        verify(streamOperations, never()).acknowledge("stream:generic:events", "generic-workers", "1700000000010-0");
        verify(streamOperations, never()).add(any(MapRecord.class));
        assertThat(dlqEventId.get()).isNull();
    }

    @Test
    void deadLetterPublishFailureDoesNotAck() throws Exception {
        when(streamOperations.add(any(MapRecord.class))).thenThrow(new IllegalStateException("redis down"));
        AtomicReference<String> dlqEventId = new AtomicReference<>();
        StreamMessageHandler<SampleGenericEvent> handler = failingHandler(
                new IllegalArgumentException("poison"), dlqEventId);

        processor.process(createRecord(
                "stream:generic:events", "1700000000011-0", new SampleGenericEvent("ORD-6", 1), 0), handler);

        verify(streamOperations).add(any(MapRecord.class));
        verify(streamOperations, never()).acknowledge("stream:generic:events", "generic-workers", "1700000000011-0");
        assertThat(dlqEventId.get()).isNull();
    }

    @Test
    void retryReEnqueueFailureDoesNotAck() throws Exception {
        when(streamOperations.add(any(MapRecord.class))).thenThrow(new IllegalStateException("redis down"));
        StreamMessageHandler<SampleGenericEvent> handler = failingHandler(
                new IllegalStateException("transient"), new AtomicReference<>());

        processor.process(createRecord(
                "stream:generic:events", "1700000000012-0", new SampleGenericEvent("ORD-7", 1), 0), handler);

        verify(streamOperations, never()).acknowledge("stream:generic:events", "generic-workers", "1700000000012-0");
    }

    private StreamMessageHandler<SampleGenericEvent> failingHandler(
            RuntimeException failure, AtomicReference<String> dlqEventId) {
        return new StreamMessageHandler<SampleGenericEvent>() {
            @Override
            public String getStreamKey() {
                return "stream:generic:events";
            }

            @Override
            public String getConsumerGroup() {
                return "generic-workers";
            }

            @Override
            public Class<SampleGenericEvent> getPayloadType() {
                return SampleGenericEvent.class;
            }

            @Override
            public void handle(StreamMessage<SampleGenericEvent> message) {
                throw failure;
            }

            @Override
            public boolean isRetryable(Throwable cause) {
                return cause instanceof IllegalStateException;
            }

            @Override
            public void onDeadLetter(StreamMessage<SampleGenericEvent> message, Throwable cause) {
                dlqEventId.set(message.getPayload().getEventId());
            }
        };
    }

    private MapRecord<String, String, String> createRecord(
            String streamKey,
            String recordId,
            SampleGenericEvent payload,
            int retryCount) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(RedisStreamFields.MESSAGE_ID, "msg-1");
        fields.put(RedisStreamFields.PAYLOAD, objectMapper.writeValueAsString(payload));
        fields.put(RedisStreamFields.RETRY_COUNT, String.valueOf(retryCount));
        fields.put(RedisStreamFields.TRACE_ID, "trace-1");
        fields.put(RedisStreamFields.CREATED_AT, Instant.now().toString());
        fields.put(RedisStreamFields.HEADERS, "{}");
        return MapRecord.create(streamKey, fields).withId(RecordId.of(recordId));
    }

    public static class SampleGenericEvent {
        private String eventId;
        private int amount;

        public SampleGenericEvent() {
        }

        public SampleGenericEvent(String eventId, int amount) {
            this.eventId = eventId;
            this.amount = amount;
        }

        public String getEventId() {
            return eventId;
        }

        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        public int getAmount() {
            return amount;
        }

        public void setAmount(int amount) {
            this.amount = amount;
        }
    }
}
