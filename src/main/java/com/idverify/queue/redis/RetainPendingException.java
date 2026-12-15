package com.idverify.queue.redis;

/**
 * Thrown by a {@link StreamMessageHandler} when the outcome of the work is not yet known and the record
 * must stay in the consumer group's pending entries list (PEL).
 * <p>
 * The processor neither ACKs, re-enqueues, nor dead-letters the record; it is redelivered later by
 * {@link RedisStreamPendingRecoveryScheduler} once it has been idle long enough.
 */
public class RetainPendingException extends RuntimeException {

    public RetainPendingException(String message) {
        super(message);
    }
}
