package com.idverify.queue.redis;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.data.redis.stream.Subscription;
import org.springframework.stereotype.Component;

/**
 * Discovers all registered {@link StreamMessageHandler} beans and binds them
 * to the Redis Stream listener container with manual acknowledgement.
 */
@Component
@ConditionalOnProperty(prefix = "redis.stream", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedisStreamConsumerManager implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamConsumerManager.class);

    private final StreamMessageListenerContainer<String, MapRecord<String, String, String>> listenerContainer;
    private final RedisStreamGroupInitializer groupInitializer;
    private final RedisStreamMessageProcessor messageProcessor;
    private final RedisStreamProperties properties;
    private final List<StreamMessageHandler<?>> handlers;
    private final String consumerName;
    private final List<Subscription> subscriptions = new ArrayList<>();
    private final AtomicBoolean running = new AtomicBoolean(false);

    public RedisStreamConsumerManager(
            StreamMessageListenerContainer<String, MapRecord<String, String, String>> listenerContainer,
            RedisStreamGroupInitializer groupInitializer,
            RedisStreamMessageProcessor messageProcessor,
            RedisStreamProperties properties,
            List<StreamMessageHandler<?>> handlers) {
        this.listenerContainer = listenerContainer;
        this.groupInitializer = groupInitializer;
        this.messageProcessor = messageProcessor;
        this.properties = properties;
        this.handlers = handlers != null ? handlers : new ArrayList<>();
        this.consumerName = properties.getConsumerNamePrefix() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public String getConsumerName() {
        return consumerName;
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        int registeredCount = 0;
        for (StreamMessageHandler<?> handler : handlers) {
            if (!handler.isEnabled()) {
                log.info("Skipping disabled StreamMessageHandler for stream={}", handler.getStreamKey());
                continue;
            }
            groupInitializer.ensureConsumerGroup(handler.getStreamKey(), handler.getConsumerGroup());
            Subscription subscription = listenerContainer.receive(
                    Consumer.from(handler.getConsumerGroup(), consumerName),
                    StreamOffset.create(handler.getStreamKey(), ReadOffset.lastConsumed()),
                    record -> messageProcessor.process(record, handler)
            );
            subscriptions.add(subscription);
            registeredCount++;
            log.info("Subscribed Redis Stream consumer={} group={} stream={}",
                    consumerName, handler.getConsumerGroup(), handler.getStreamKey());
        }

        if (registeredCount > 0) {
            listenerContainer.start();
            log.info("Started Redis Stream listener container with {} active subscription(s)", registeredCount);
        } else {
            log.info("No enabled StreamMessageHandler beans found; listener container not started.");
        }
    }

    @Override
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        for (Subscription subscription : subscriptions) {
            listenerContainer.remove(subscription);
        }
        subscriptions.clear();
        if (listenerContainer.isRunning()) {
            listenerContainer.stop();
        }
        log.info("Stopped Redis Stream listener container for consumer={}", consumerName);
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 100;
    }
}
