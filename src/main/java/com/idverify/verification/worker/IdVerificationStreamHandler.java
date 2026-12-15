package com.idverify.verification.worker;

import com.idverify.queue.redis.StreamMessage;
import com.idverify.queue.redis.StreamMessageHandler;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.dto.CopyCheckTask;
import com.idverify.verification.service.CopyCheckService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * Bridges the generic Redis Stream consumer to the copy-detection worker. This worker performs copy detection
 * only; OCR and everything after it runs on the AP request side.
 */
@Component
public class IdVerificationStreamHandler implements StreamMessageHandler<CopyCheckTask> {

    private static final Logger log = LoggerFactory.getLogger(IdVerificationStreamHandler.class);

    private final IdVerificationProperties properties;
    private final CopyCheckService copyCheckService;

    public IdVerificationStreamHandler(IdVerificationProperties properties, CopyCheckService copyCheckService) {
        this.properties = properties;
        this.copyCheckService = copyCheckService;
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
    public Class<CopyCheckTask> getPayloadType() {
        return CopyCheckTask.class;
    }

    @Override
    public boolean isEnabled() {
        return properties.getWorker().isEnabled();
    }

    @Override
    public void handle(StreamMessage<CopyCheckTask> message) {
        CopyCheckTask task = message.getPayload();
        log.info("Consuming copy check task jobId={} recordId={} retryCount={}",
                task.getJobId(), message.getRecordId(), message.getRetryCount());
        copyCheckService.handle(task.getJobId());
    }

    /**
     * Only infrastructure (Redis) failures are re-enqueued. External-call ambiguity is handled inside the service
     * through PEL retention, never through queue retries.
     */
    @Override
    public boolean isRetryable(Throwable cause) {
        return cause instanceof DataAccessException;
    }

    @Override
    public void onDeadLetter(StreamMessage<CopyCheckTask> message, Throwable cause) {
        CopyCheckTask task = message.getPayload();
        if (task != null && task.getJobId() != null) {
            copyCheckService.markFailedAfterDeadLetter(task.getJobId());
        }
    }
}
