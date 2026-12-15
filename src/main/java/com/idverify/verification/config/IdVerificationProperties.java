package com.idverify.verification.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "id-verification")
public class IdVerificationProperties {

    private Worker worker = new Worker();
    private Queue queue = new Queue();
    private Storage storage = new Storage();
    private Policy policy = new Policy();

    public Worker getWorker() {
        return worker;
    }

    public void setWorker(Worker worker) {
        this.worker = worker;
    }

    public Queue getQueue() {
        return queue;
    }

    public void setQueue(Queue queue) {
        this.queue = queue;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public Policy getPolicy() {
        return policy;
    }

    public void setPolicy(Policy policy) {
        this.policy = policy;
    }

    public static class Worker {
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class Queue {
        private String streamKey = "stream:id-verification:request";
        private String consumerGroup = "id-verification-workers";

        public String getStreamKey() {
            return streamKey;
        }

        public void setStreamKey(String streamKey) {
            this.streamKey = streamKey;
        }

        public String getConsumerGroup() {
            return consumerGroup;
        }

        public void setConsumerGroup(String consumerGroup) {
            this.consumerGroup = consumerGroup;
        }
    }

    public static class Storage {
        private String stateKeyPrefix = "id-verify:state:";
        private String imageKeyPrefix = "id-verify:image:";
        private Duration stateTtl = Duration.ofMinutes(30);
        private Duration imageTtl = Duration.ofMinutes(10);

        public String getStateKeyPrefix() {
            return stateKeyPrefix;
        }

        public void setStateKeyPrefix(String stateKeyPrefix) {
            this.stateKeyPrefix = stateKeyPrefix;
        }

        public String getImageKeyPrefix() {
            return imageKeyPrefix;
        }

        public void setImageKeyPrefix(String imageKeyPrefix) {
            this.imageKeyPrefix = imageKeyPrefix;
        }

        public Duration getStateTtl() {
            return stateTtl;
        }

        public void setStateTtl(Duration stateTtl) {
            this.stateTtl = stateTtl;
        }

        public Duration getImageTtl() {
            return imageTtl;
        }

        public void setImageTtl(Duration imageTtl) {
            this.imageTtl = imageTtl;
        }
    }

    public static class Policy {
        private double minOcrConfidence = 0.70;
        private double minRealScore = 0.80;
        private long maxImageSizeBytes = 10 * 1024 * 1024L;
        private boolean requireIdTypeMatch = true;

        public double getMinOcrConfidence() {
            return minOcrConfidence;
        }

        public void setMinOcrConfidence(double minOcrConfidence) {
            this.minOcrConfidence = minOcrConfidence;
        }

        public double getMinRealScore() {
            return minRealScore;
        }

        public void setMinRealScore(double minRealScore) {
            this.minRealScore = minRealScore;
        }

        public long getMaxImageSizeBytes() {
            return maxImageSizeBytes;
        }

        public void setMaxImageSizeBytes(long maxImageSizeBytes) {
            this.maxImageSizeBytes = maxImageSizeBytes;
        }

        public boolean isRequireIdTypeMatch() {
            return requireIdTypeMatch;
        }

        public void setRequireIdTypeMatch(boolean requireIdTypeMatch) {
            this.requireIdTypeMatch = requireIdTypeMatch;
        }
    }
}
