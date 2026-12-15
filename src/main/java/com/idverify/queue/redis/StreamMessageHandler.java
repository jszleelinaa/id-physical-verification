package com.idverify.queue.redis;

/**
 * Domain-agnostic handler contract for consuming messages from a Redis Stream.
 * Any feature domain can implement this interface and register it as a Spring bean.
 */
public interface StreamMessageHandler<T> {

    String getStreamKey();

    String getConsumerGroup();

    Class<T> getPayloadType();

    void handle(StreamMessage<T> message);

    default boolean isRetryable(Throwable cause) {
        return true;
    }

    default void onDeadLetter(StreamMessage<T> message, Throwable cause) {
        // Optional hook for domain-specific terminal failure handling
    }

    default boolean isEnabled() {
        return true;
    }
}
