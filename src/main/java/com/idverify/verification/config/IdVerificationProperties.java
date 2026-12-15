package com.idverify.verification.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "id-verification")
public class IdVerificationProperties {

    private Worker worker = new Worker();
    private Queue queue = new Queue();
    private Storage storage = new Storage();
    private Lock lock = new Lock();
    private CopyCheck copyCheck = new CopyCheck();
    private Registration registration = new Registration();
    private Executor executor = new Executor();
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

    public Lock getLock() {
        return lock;
    }

    public void setLock(Lock lock) {
        this.lock = lock;
    }

    public CopyCheck getCopyCheck() {
        return copyCheck;
    }

    public void setCopyCheck(CopyCheck copyCheck) {
        this.copyCheck = copyCheck;
    }

    public Registration getRegistration() {
        return registration;
    }

    public void setRegistration(Registration registration) {
        this.registration = registration;
    }

    public Executor getExecutor() {
        return executor;
    }

    public void setExecutor(Executor executor) {
        this.executor = executor;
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
        private String transactionKeyPrefix = "id-verify:tx:";
        private Duration stateTtl = Duration.ofMinutes(30);
        private Duration imageTtl = Duration.ofMinutes(20);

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

        public String getTransactionKeyPrefix() {
            return transactionKeyPrefix;
        }

        public void setTransactionKeyPrefix(String transactionKeyPrefix) {
            this.transactionKeyPrefix = transactionKeyPrefix;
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

    public static class Lock {
        private String keyPrefix = "id-verify:lock:";
        private Duration ocrTtl = Duration.ofSeconds(60);
        private Duration registrationTtl = Duration.ofSeconds(60);

        public String getKeyPrefix() {
            return keyPrefix;
        }

        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
        }

        public Duration getOcrTtl() {
            return ocrTtl;
        }

        public void setOcrTtl(Duration ocrTtl) {
            this.ocrTtl = ocrTtl;
        }

        public Duration getRegistrationTtl() {
            return registrationTtl;
        }

        public void setRegistrationTtl(Duration registrationTtl) {
            this.registrationTtl = registrationTtl;
        }
    }

    public static class CopyCheck {
        private String reconcileKey = "id-verify:reconcile:copy";
        private Duration reconcileDeadline = Duration.ofMinutes(5);
        private int maxReconcileAttempts = 5;

        public String getReconcileKey() {
            return reconcileKey;
        }

        public void setReconcileKey(String reconcileKey) {
            this.reconcileKey = reconcileKey;
        }

        public Duration getReconcileDeadline() {
            return reconcileDeadline;
        }

        public void setReconcileDeadline(Duration reconcileDeadline) {
            this.reconcileDeadline = reconcileDeadline;
        }

        public int getMaxReconcileAttempts() {
            return maxReconcileAttempts;
        }

        public void setMaxReconcileAttempts(int maxReconcileAttempts) {
            this.maxReconcileAttempts = maxReconcileAttempts;
        }
    }

    public static class Registration {
        private String reconcileKey = "id-verify:reconcile:registration";
        private Duration reconcileDeadline = Duration.ofMinutes(30);
        private Duration initialBackoff = Duration.ofSeconds(30);
        private Duration maxBackoff = Duration.ofMinutes(5);
        private Scheduler scheduler = new Scheduler();

        public String getReconcileKey() {
            return reconcileKey;
        }

        public void setReconcileKey(String reconcileKey) {
            this.reconcileKey = reconcileKey;
        }

        public Duration getReconcileDeadline() {
            return reconcileDeadline;
        }

        public void setReconcileDeadline(Duration reconcileDeadline) {
            this.reconcileDeadline = reconcileDeadline;
        }

        public Duration getInitialBackoff() {
            return initialBackoff;
        }

        public void setInitialBackoff(Duration initialBackoff) {
            this.initialBackoff = initialBackoff;
        }

        public Duration getMaxBackoff() {
            return maxBackoff;
        }

        public void setMaxBackoff(Duration maxBackoff) {
            this.maxBackoff = maxBackoff;
        }

        public Scheduler getScheduler() {
            return scheduler;
        }

        public void setScheduler(Scheduler scheduler) {
            this.scheduler = scheduler;
        }
    }

    public static class Scheduler {
        private boolean enabled = true;
        private long fixedDelayMs = 30000;
        private int batchSize = 20;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getFixedDelayMs() {
            return fixedDelayMs;
        }

        public void setFixedDelayMs(long fixedDelayMs) {
            this.fixedDelayMs = fixedDelayMs;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }
    }

    public static class Executor {
        private int corePoolSize = 4;
        private int maxPoolSize = 8;
        private int queueCapacity = 50;

        public int getCorePoolSize() {
            return corePoolSize;
        }

        public void setCorePoolSize(int corePoolSize) {
            this.corePoolSize = corePoolSize;
        }

        public int getMaxPoolSize() {
            return maxPoolSize;
        }

        public void setMaxPoolSize(int maxPoolSize) {
            this.maxPoolSize = maxPoolSize;
        }

        public int getQueueCapacity() {
            return queueCapacity;
        }

        public void setQueueCapacity(int queueCapacity) {
            this.queueCapacity = queueCapacity;
        }
    }

    public static class Policy {
        private double minOcrConfidence = 0.70;
        private double minRealScore = 0.80;
        private long maxImageSizeBytes = 10L * 1024 * 1024;
        private boolean requireIdTypeMatch = true;
        private Duration inProgressStaleAfter = Duration.ofMinutes(2);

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

        public Duration getInProgressStaleAfter() {
            return inProgressStaleAfter;
        }

        public void setInProgressStaleAfter(Duration inProgressStaleAfter) {
            this.inProgressStaleAfter = inProgressStaleAfter;
        }
    }
}
