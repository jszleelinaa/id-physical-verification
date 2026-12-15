package com.idverify.queue.redis;

public final class RedisStreamFields {

    public static final String MESSAGE_ID = "messageId";
    public static final String PAYLOAD = "payload";
    public static final String PAYLOAD_TYPE = "payloadType";
    public static final String RETRY_COUNT = "retryCount";
    public static final String TRACE_ID = "traceId";
    public static final String CREATED_AT = "createdAt";
    public static final String HEADERS = "headers";
    public static final String ERROR_REASON = "errorReason";
    public static final String SOURCE_STREAM = "sourceStream";
    public static final String SOURCE_RECORD_ID = "sourceRecordId";

    private RedisStreamFields() {
    }
}
