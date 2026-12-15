package com.idverify.verification.worker;

import com.idverify.exception.ExternalSolutionException;
import com.idverify.queue.redis.StreamMessage;
import com.idverify.queue.redis.StreamMessageHandler;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.dto.IdVerificationTaskMessage;
import com.idverify.verification.service.IdVerificationProcessorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Domain-specific Redis Stream consumer bridging the generic queue module
 * ({@link StreamMessageHandler}) to {@link IdVerificationProcessorService}.
 */
@Component
public class IdVerificationStreamHandler implements StreamMessageHandler<IdVerificationTaskMessage> {

    private static final Logger log = LoggerFactory.getLogger(IdVerificationStreamHandler.class);

    private final IdVerificationProperties properties;
    private final IdVerificationProcessorService processorService;

    public IdVerificationStreamHandler(
            IdVerificationProperties properties,
            IdVerificationProcessorService processorService) {
        this.properties = properties;
        this.processorService = processorService;
    }

    @Override
    public String getStreamKey() {
        return properties.getQueue().getStreamKey();
    }

    @Override
    public String getConsumerGroup() {
        return properties.getQueue().getConsumerGroup();
    }

    @Override
    public Class<IdVerificationTaskMessage> getPayloadType() {
        return IdVerificationTaskMessage.class;
    }

    @Override
    public boolean isEnabled() {
        return properties.getWorker().isEnabled();
    }

    @Override
    public void handle(StreamMessage<IdVerificationTaskMessage> message) {
        IdVerificationTaskMessage task = message.getPayload();
        log.info("Consuming ID verification task verificationId={} recordId={} retryCount={}",
                task.getVerificationId(), message.getRecordId(), message.getRetryCount());
        processorService.process(task.getVerificationId());
    }

    @Override
    public boolean isRetryable(Throwable cause) {
        if (cause instanceof ExternalSolutionException) {
            return ((ExternalSolutionException) cause).isRetryable();
        }
        return false;
    }

    @Override
    public void onDeadLetter(StreamMessage<IdVerificationTaskMessage> message, Throwable cause) {
        IdVerificationTaskMessage task = message.getPayload();
        if (task != null && task.getVerificationId() != null) {
            processorService.markFailed(task.getVerificationId(), cause);
        }
    }
}
