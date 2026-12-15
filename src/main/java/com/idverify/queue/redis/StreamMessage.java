package com.idverify.queue.redis;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;

public class StreamMessage<T> {

    private final String streamKey;
    private final String recordId;
    private final String messageId;
    private final T payload;
    private final int retryCount;
    private final String traceId;
    private final Instant createdAt;
    private final Map<String, String> headers;

    public StreamMessage(
            String streamKey,
            String recordId,
            String messageId,
            T payload,
            int retryCount,
            String traceId,
            Instant createdAt,
            Map<String, String> headers) {
        this.streamKey = streamKey;
        this.recordId = recordId;
        this.messageId = messageId;
        this.payload = payload;
        this.retryCount = retryCount;
        this.traceId = traceId;
        this.createdAt = createdAt;
        this.headers = headers != null ? Collections.unmodifiableMap(headers) : Collections.emptyMap();
    }

    public String getStreamKey() {
        return streamKey;
    }

    public String getRecordId() {
        return recordId;
    }

    public String getMessageId() {
        return messageId;
    }

    public T getPayload() {
        return payload;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public String getTraceId() {
        return traceId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }
}
