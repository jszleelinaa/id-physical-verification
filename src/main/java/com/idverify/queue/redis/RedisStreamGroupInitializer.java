package com.idverify.queue.redis;

import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Idempotently creates Redis Stream consumer groups using XGROUP CREATE ... MKSTREAM.
 */
@Component
public class RedisStreamGroupInitializer {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamGroupInitializer.class);

    private final StringRedisTemplate redisTemplate;

    public RedisStreamGroupInitializer(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void ensureConsumerGroup(String streamKey, String consumerGroup) {
        try {
            redisTemplate.execute((RedisCallback<Void>) connection -> {
                connection.streamCommands().xGroupCreate(
                        streamKey.getBytes(StandardCharsets.UTF_8),
                        consumerGroup,
                        ReadOffset.from("0-0"),
                        true
                );
                return null;
            });
            log.info("Created Redis Stream consumer group: stream={} group={}", streamKey, consumerGroup);
        } catch (Exception ex) {
            if (isBusyGroupError(ex)) {
                log.debug("Redis Stream consumer group already exists: stream={} group={}", streamKey, consumerGroup);
            } else {
                throw ex;
            }
        }
    }

    private boolean isBusyGroupError(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains("BUSYGROUP")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
