package com.idverify.verification.service;

import com.idverify.client.common.ExternalCallOutcome;
import com.idverify.client.core.CoreSystemFeignClient;
import com.idverify.client.core.dto.CoreEncryptedRequest;
import com.idverify.client.core.dto.CoreEncryptedResponse;
import com.idverify.client.core.dto.RegistrationPayload;
import com.idverify.client.core.dto.RegistrationResultPayload;
import com.idverify.common.crypto.DamoJsonCodec;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.config.VerificationAsyncConfig;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.IdentityFields;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.repository.IdVerificationStateRepository;
import com.idverify.verification.repository.JobLockManager;
import com.idverify.verification.repository.ReconciliationRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Registers a GENUINE verification with the core system. A lost/ambiguous response moves the job to
 * {@code REGISTRATION_PENDING}; it is then reconciled by inquiry (scheduler and on poll) until the deadline.
 */
@Service
public class RegistrationService {

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);
    static final String LOCK_PURPOSE = "registration";

    enum Outcome { REGISTERED, REJECTED, AMBIGUOUS }

    private final IdVerificationStateRepository repository;
    private final ReconciliationRegistry reconciliationRegistry;
    private final JobLockManager lockManager;
    private final CoreSystemFeignClient coreSystemClient;
    private final DamoJsonCodec damoJsonCodec;
    private final IdVerificationProperties properties;
    private final Executor executor;
    private final Clock clock;

    public RegistrationService(
            IdVerificationStateRepository repository,
            ReconciliationRegistry reconciliationRegistry,
            JobLockManager lockManager,
            CoreSystemFeignClient coreSystemClient,
            DamoJsonCodec damoJsonCodec,
            IdVerificationProperties properties,
            @Qualifier(VerificationAsyncConfig.EXECUTOR_BEAN) Executor executor,
            Clock clock) {
        this.repository = repository;
        this.reconciliationRegistry = reconciliationRegistry;
        this.lockManager = lockManager;
        this.coreSystemClient = coreSystemClient;
        this.damoJsonCodec = damoJsonCodec;
        this.properties = properties;
        this.executor = executor;
        this.clock = clock;
    }

    /**
     * Sends the registration for a job in {@code REGISTRATION_IN_PROGRESS} and records the outcome.
     */
    public IdVerificationRecord register(IdVerificationRecord inProgress) {
        Attempt attempt = send(inProgress);
        switch (attempt.outcome) {
            case REGISTERED:
                return succeed(inProgress, attempt.registrationId).orElse(inProgress);
            case REJECTED:
                return rejectRegistration(inProgress).orElse(inProgress);
            default:
                return markPending(inProgress).orElse(inProgress);
        }
    }

    /**
     * Moves a {@code REGISTRATION_IN_PROGRESS} job whose request thread died into reconciliation.
     */
    public Optional<IdVerificationRecord> markPending(IdVerificationRecord inProgress) {
        Instant now = clock.instant();
        Optional<IdVerificationRecord> pending = repository.transition(inProgress, VerificationStatus.REGISTRATION_PENDING, r -> {
            r.setNextAction(NextAction.WAIT);
            r.setReasonCode(ReasonCode.REGISTRATION_CONFIRMING);
            r.setRegistrationPendingSince(now);
            r.setRegistrationReconcileAttempts(0);
        });
        if (pending.isPresent()) {
            reconciliationRegistry.schedule(registryKey(), inProgress.getJobId(),
                    now.plus(properties.getRegistration().getInitialBackoff()));
            log.warn("Registration outcome unknown; reconciling jobId={}", inProgress.getJobId());
        }
        return pending;
    }

    /**
     * Starts asynchronous reconciliation from a status poll when the job is due. Never blocks.
     */
    public void triggerIfDue(IdVerificationRecord record) {
        if (record.getStatus() != VerificationStatus.REGISTRATION_PENDING) {
            return;
        }
        Optional<Instant> dueAt = reconciliationRegistry.dueAt(registryKey(), record.getJobId());
        if (dueAt.isPresent() && dueAt.get().isAfter(clock.instant())) {
            return;
        }
        Optional<String> owner = lockManager.tryAcquire(LOCK_PURPOSE, record.getJobId(),
                properties.getLock().getRegistrationTtl());
        if (owner.isEmpty()) {
            return;
        }
        try {
            executor.execute(() -> reconcileAndRelease(record.getJobId(), owner.get()));
        } catch (RejectedExecutionException ex) {
            lockManager.release(LOCK_PURPOSE, record.getJobId(), owner.get());
        }
    }

    /**
     * Reconciles all due jobs; used by the scheduler on every pod (the per-job lock prevents duplicates).
     */
    public int reconcileDue(int limit) {
        List<String> due = reconciliationRegistry.findDue(registryKey(), clock.instant(), limit);
        int processed = 0;
        for (String jobId : due) {
            Optional<String> owner = lockManager.tryAcquire(LOCK_PURPOSE, jobId, properties.getLock().getRegistrationTtl());
            if (owner.isEmpty()) {
                continue;
            }
            reconcileAndRelease(jobId, owner.get());
            processed++;
        }
        return processed;
    }

    private void reconcileAndRelease(String jobId, String owner) {
        try {
            reconcile(jobId);
        } catch (Exception ex) {
            log.error("Registration reconciliation crashed jobId={}", jobId, ex);
        } finally {
            lockManager.release(LOCK_PURPOSE, jobId, owner);
        }
    }

    void reconcile(String jobId) {
        Optional<IdVerificationRecord> found = repository.find(jobId);
        if (found.isEmpty() || found.get().getStatus() != VerificationStatus.REGISTRATION_PENDING) {
            reconciliationRegistry.remove(registryKey(), jobId);
            return;
        }
        IdVerificationRecord pending = found.get();
        Instant now = clock.instant();
        Instant since = pending.getRegistrationPendingSince() != null ? pending.getRegistrationPendingSince() : now;
        if (now.isAfter(since.plus(properties.getRegistration().getReconcileDeadline()))) {
            Optional<IdVerificationRecord> unresolved = repository.transition(
                    pending, VerificationStatus.REGISTRATION_UNRESOLVED, r -> {
                        r.setNextAction(NextAction.NONE);
                        r.setReasonCode(ReasonCode.REGISTRATION_UNRESOLVED);
                        r.setCompletedAt(now);
                        r.clearSensitiveFields();
                    });
            if (unresolved.isPresent()) {
                reconciliationRegistry.remove(registryKey(), jobId);
                log.error("Registration unresolved after deadline jobId={} attempts={}",
                        jobId, pending.getRegistrationReconcileAttempts());
            }
            return;
        }

        Optional<IdVerificationRecord> counted = repository.update(pending,
                r -> r.setRegistrationReconcileAttempts(r.getRegistrationReconcileAttempts() + 1));
        if (counted.isEmpty()) {
            return;
        }
        IdVerificationRecord current = counted.get();

        CoreEncryptedResponse inquiry;
        try {
            inquiry = coreSystemClient.getRegistration(current.getTransactionId());
        } catch (Exception ex) {
            if (ExternalCallOutcome.classify(ex) == ExternalCallOutcome.NOT_FOUND) {
                resend(current);
            } else {
                log.warn("Registration inquiry failed jobId={}: {}", jobId, ex.getMessage());
                backoff(current);
            }
            return;
        }
        Optional<RegistrationResultPayload> result = decode(inquiry);
        if (result.isPresent() && result.get().isRegistered()) {
            succeed(current, result.get().getRegistrationId());
        } else {
            // Only HTTP 404 means "not registered"; any other answer is not trusted enough to resend.
            backoff(current);
        }
    }

    private void resend(IdVerificationRecord current) {
        log.info("Core system has no registration; resending jobId={}", current.getJobId());
        Attempt attempt = send(current);
        if (attempt.outcome == Outcome.REGISTERED) {
            succeed(current, attempt.registrationId);
        } else if (attempt.outcome == Outcome.REJECTED) {
            rejectRegistration(current);
        } else {
            backoff(current);
        }
    }

    private Attempt send(IdVerificationRecord record) {
        IdentityFields fields = damoJsonCodec.decrypt(record.getEncryptedConfirmedFields(), IdentityFields.class);
        RegistrationPayload payload = new RegistrationPayload();
        payload.setUserId(record.getUserId());
        payload.setJobId(record.getJobId());
        payload.setIdCardType(record.getIdCardType().name());
        payload.setName(fields.getName());
        payload.setResidentRegistrationNumber(fields.getResidentRegistrationNumber());
        payload.setIssueDate(fields.getIssueDate());
        payload.setDriverLicenseNumber(fields.getDriverLicenseNumber());
        payload.setVerifiedAt(record.getStatusChangedAt());
        CoreEncryptedRequest request = new CoreEncryptedRequest(record.getTransactionId(), damoJsonCodec.encrypt(payload));

        CoreEncryptedResponse response;
        try {
            response = coreSystemClient.register(record.getTransactionId(), request);
        } catch (Exception ex) {
            ExternalCallOutcome outcome = ExternalCallOutcome.classify(ex);
            log.warn("Registration call failed jobId={} outcome={}: {}", record.getJobId(), outcome, ex.getMessage());
            return new Attempt(outcome == ExternalCallOutcome.REJECTED ? Outcome.REJECTED : Outcome.AMBIGUOUS, null);
        }
        if (response == null) {
            return new Attempt(Outcome.AMBIGUOUS, null);
        }
        if (!response.isSuccess()) {
            log.warn("Registration rejected by core jobId={} resultCode={}", record.getJobId(), response.getResultCode());
            return new Attempt(Outcome.REJECTED, null);
        }
        Optional<RegistrationResultPayload> result = decode(response);
        if (result.isEmpty()) {
            return new Attempt(Outcome.AMBIGUOUS, null);
        }
        return result.get().isRegistered()
                ? new Attempt(Outcome.REGISTERED, result.get().getRegistrationId())
                : new Attempt(Outcome.REJECTED, null);
    }

    private Optional<RegistrationResultPayload> decode(CoreEncryptedResponse response) {
        if (response == null || !response.isSuccess() || response.getEncryptedPayload() == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(damoJsonCodec.decrypt(response.getEncryptedPayload(), RegistrationResultPayload.class));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    private Optional<IdVerificationRecord> succeed(IdVerificationRecord current, String registrationId) {
        Optional<IdVerificationRecord> succeeded = repository.transition(current, VerificationStatus.AUTH_SUCCEEDED, r -> {
            r.setNextAction(NextAction.NONE);
            r.setReasonCode(null);
            r.setRegistrationId(registrationId);
            r.setCompletedAt(clock.instant());
            r.clearSensitiveFields();
        });
        if (succeeded.isPresent()) {
            reconciliationRegistry.remove(registryKey(), current.getJobId());
            log.info("Physical verification registered jobId={}", current.getJobId());
        }
        return succeeded;
    }

    private Optional<IdVerificationRecord> rejectRegistration(IdVerificationRecord current) {
        Optional<IdVerificationRecord> failed = repository.transition(current, VerificationStatus.REGISTRATION_FAILED, r -> {
            r.setNextAction(NextAction.NONE);
            r.setReasonCode(ReasonCode.REGISTRATION_REJECTED);
            r.setCompletedAt(clock.instant());
            r.clearSensitiveFields();
        });
        failed.ifPresent(r -> reconciliationRegistry.remove(registryKey(), current.getJobId()));
        return failed;
    }

    private void backoff(IdVerificationRecord current) {
        IdVerificationProperties.Registration config = properties.getRegistration();
        int exponent = Math.min(Math.max(current.getRegistrationReconcileAttempts() - 1, 0), 16);
        Duration delay = config.getInitialBackoff().multipliedBy(1L << exponent);
        if (delay.compareTo(config.getMaxBackoff()) > 0) {
            delay = config.getMaxBackoff();
        }
        reconciliationRegistry.schedule(registryKey(), current.getJobId(), clock.instant().plus(delay));
    }

    private String registryKey() {
        return properties.getRegistration().getReconcileKey();
    }

    private static final class Attempt {
        private final Outcome outcome;
        private final String registrationId;

        private Attempt(Outcome outcome, String registrationId) {
            this.outcome = outcome;
            this.registrationId = registrationId;
        }
    }
}
