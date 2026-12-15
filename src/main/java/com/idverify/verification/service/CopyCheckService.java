package com.idverify.verification.service;

import com.idverify.client.common.ExternalCallOutcome;
import com.idverify.client.copydetection.CopyDetectionFeignClient;
import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.client.copydetection.dto.CopyDetectionResponse;
import com.idverify.queue.redis.RetainPendingException;
import com.idverify.session.ActiveSession;
import com.idverify.session.EncryptedPayload;
import com.idverify.session.WebSessionService;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.CopyCheckVerdict;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.SpoofType;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.repository.IdVerificationStateRepository;
import com.idverify.verification.repository.ReconciliationRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Worker-side copy detection. The only external call made from the queue consumer.
 * <p>
 * An ambiguous call outcome is never blindly re-sent: the job becomes {@code COPY_CHECK_RESULT_PENDING}, the stream
 * record stays in the PEL ({@link RetainPendingException}), and on redelivery the result is looked up by
 * transaction id first.
 */
@Service
public class CopyCheckService {

    private static final Logger log = LoggerFactory.getLogger(CopyCheckService.class);
    private static final int MAX_APPLY_ATTEMPTS = 3;

    private final IdVerificationStateRepository repository;
    private final ReconciliationRegistry reconciliationRegistry;
    private final WebSessionService webSessionService;
    private final CopyDetectionFeignClient copyDetectionClient;
    private final IdVerificationProperties properties;
    private final Clock clock;

    public CopyCheckService(
            IdVerificationStateRepository repository,
            ReconciliationRegistry reconciliationRegistry,
            WebSessionService webSessionService,
            CopyDetectionFeignClient copyDetectionClient,
            IdVerificationProperties properties,
            Clock clock) {
        this.repository = repository;
        this.reconciliationRegistry = reconciliationRegistry;
        this.webSessionService = webSessionService;
        this.copyDetectionClient = copyDetectionClient;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Handles one stream delivery for {@code jobId}. Returns normally when the record may be ACKed.
     *
     * @throws RetainPendingException     when the outcome is still unknown
     * @throws CopyCheckUnresolvedException when reconciliation gave up; the record must be dead-lettered
     */
    public void handle(String jobId) {
        Optional<IdVerificationRecord> found = repository.find(jobId);
        if (found.isEmpty()) {
            log.warn("Copy check skipped: job not found or expired jobId={}", jobId);
            return;
        }
        IdVerificationRecord record = found.get();
        switch (record.getStatus()) {
            case RECEIVED:
                startCheck(record);
                return;
            case COPY_CHECK_IN_PROGRESS:
                // Redelivered while in progress: the previous consumer died mid-call, so the outcome is unknown.
                markPending(record, "redelivered while in progress").ifPresent(this::reconcile);
                return;
            case COPY_CHECK_RESULT_PENDING:
                reconcile(record);
                return;
            default:
                log.info("Copy check delivery ignored jobId={} status={}", jobId, record.getStatus());
        }
    }

    /**
     * Called after the stream record was dead-lettered for a non-reconciliation failure.
     */
    public void markFailedAfterDeadLetter(String jobId) {
        repository.find(jobId).ifPresent(record -> {
            VerificationStatus status = record.getStatus();
            if (status == VerificationStatus.RECEIVED
                    || status == VerificationStatus.COPY_CHECK_IN_PROGRESS
                    || status == VerificationStatus.COPY_CHECK_RESULT_PENDING) {
                repository.transition(record, VerificationStatus.FAILED, r -> {
                    r.setNextAction(NextAction.RETRY);
                    r.setReasonCode(ReasonCode.SYSTEM_ERROR);
                    r.setCompletedAt(clock.instant());
                });
                reconciliationRegistry.remove(properties.getCopyCheck().getReconcileKey(), jobId);
            }
        });
    }

    /**
     * Timeout guard for a copy check whose stream delivery was lost (e.g. trimmed from the stream while pending):
     * once well past the reconciliation deadline the job is failed as unresolved so the user can retry.
     * Makes no external call.
     */
    public Optional<IdVerificationRecord> expireIfAbandoned(IdVerificationRecord record) {
        if (!isAwaitingResult(record.getStatus()) || record.getStatusChangedAt() == null) {
            return Optional.empty();
        }
        Instant abandonedAt = record.getStatusChangedAt()
                .plus(properties.getCopyCheck().getReconcileDeadline())
                .plus(properties.getPolicy().getInProgressStaleAfter());
        if (!abandonedAt.isBefore(clock.instant())) {
            return Optional.empty();
        }
        Optional<IdVerificationRecord> failed = repository.transition(record, VerificationStatus.FAILED, r -> {
            r.setNextAction(NextAction.RETRY);
            r.setReasonCode(ReasonCode.COPY_CHECK_UNRESOLVED);
            r.setCompletedAt(clock.instant());
        });
        if (failed.isPresent()) {
            reconciliationRegistry.remove(properties.getCopyCheck().getReconcileKey(), record.getJobId());
            log.warn("Copy check abandoned without delivery; failing jobId={} status={}", record.getJobId(), record.getStatus());
        }
        return failed;
    }

    private void startCheck(IdVerificationRecord received) {
        Optional<IdVerificationRecord> claimed = repository.transition(
                received, VerificationStatus.COPY_CHECK_IN_PROGRESS, r -> {
                    r.setNextAction(NextAction.WAIT);
                    r.setReasonCode(null);
                });
        if (claimed.isEmpty()) {
            log.info("Copy check start lost CAS jobId={}", received.getJobId());
            return;
        }
        IdVerificationRecord current = claimed.get();

        Optional<ActiveSession> session = webSessionService.findSession(current.getSessionToken());
        if (session.isEmpty()) {
            fail(current, NextAction.NONE, ReasonCode.SESSION_EXPIRED);
            return;
        }
        Optional<EncryptedPayload> image = repository.findImage(current.getJobId());
        if (image.isEmpty()) {
            reject(current, ReasonCode.IMAGE_EXPIRED, null);
            return;
        }
        String imageBase64 = Base64.getEncoder().encodeToString(webSessionService.decrypt(session.get(), image.get()));
        CopyDetectionRequest request = new CopyDetectionRequest(
                current.getTransactionId(), current.getIdCardType().name(), imageBase64, current.getDeviceInfo());

        CopyDetectionResponse response;
        try {
            response = copyDetectionClient.analyze(current.getTransactionId(), request);
        } catch (Exception ex) {
            onAnalyzeFailure(current, ex);
            return;
        }
        if (response == null) {
            markPending(current, "empty analyze response");
            throw new RetainPendingException("Copy detection returned an empty body for job " + current.getJobId());
        }
        applyDefiniteResult(current, response);
    }

    private void onAnalyzeFailure(IdVerificationRecord current, Exception ex) {
        ExternalCallOutcome outcome = ExternalCallOutcome.classify(ex);
        if (outcome == ExternalCallOutcome.REJECTED) {
            log.warn("Copy detection rejected request jobId={}: {}", current.getJobId(), ex.getMessage());
            reject(current, ReasonCode.COPY_CHECK_REQUEST_REJECTED, null);
            return;
        }
        log.warn("Copy detection outcome unknown jobId={} outcome={}: {}", current.getJobId(), outcome, ex.getMessage());
        markPending(current, ex.getClass().getSimpleName());
        throw new RetainPendingException("Copy detection outcome unknown for job " + current.getJobId());
    }

    private Optional<IdVerificationRecord> markPending(IdVerificationRecord current, String cause) {
        Instant now = clock.instant();
        Optional<IdVerificationRecord> pending = repository.transition(
                current, VerificationStatus.COPY_CHECK_RESULT_PENDING, r -> {
                    r.setNextAction(NextAction.WAIT);
                    r.setReasonCode(ReasonCode.COPY_CHECK_RESULT_CONFIRMING);
                    if (r.getCopyCheckPendingSince() == null) {
                        r.setCopyCheckPendingSince(now);
                    }
                });
        if (pending.isPresent()) {
            reconciliationRegistry.schedule(properties.getCopyCheck().getReconcileKey(), current.getJobId(), now);
            log.info("Copy check marked pending jobId={} cause={}", current.getJobId(), cause);
        }
        return pending;
    }

    private void reconcile(IdVerificationRecord pending) {
        IdVerificationProperties.CopyCheck config = properties.getCopyCheck();
        Instant now = clock.instant();
        Instant since = pending.getCopyCheckPendingSince() != null ? pending.getCopyCheckPendingSince() : now;
        boolean deadlinePassed = now.isAfter(since.plus(config.getReconcileDeadline()));
        if (deadlinePassed || pending.getCopyCheckReconcileAttempts() >= config.getMaxReconcileAttempts()) {
            fail(pending, NextAction.RETRY, ReasonCode.COPY_CHECK_UNRESOLVED);
            throw new CopyCheckUnresolvedException(pending.getJobId(), pending.getCopyCheckReconcileAttempts());
        }

        Optional<IdVerificationRecord> counted = repository.update(pending,
                r -> r.setCopyCheckReconcileAttempts(r.getCopyCheckReconcileAttempts() + 1));
        if (counted.isEmpty()) {
            return;
        }
        IdVerificationRecord current = counted.get();

        CopyDetectionResponse result;
        try {
            result = copyDetectionClient.getResult(current.getTransactionId());
        } catch (Exception ex) {
            if (ExternalCallOutcome.classify(ex) == ExternalCallOutcome.NOT_FOUND) {
                resendOnce(current);
                return;
            }
            log.warn("Copy detection inquiry failed jobId={} attempt={}: {}",
                    current.getJobId(), current.getCopyCheckReconcileAttempts(), ex.getMessage());
            throw new RetainPendingException("Copy detection inquiry failed for job " + current.getJobId());
        }
        if (result == null) {
            throw new RetainPendingException("Copy detection inquiry returned an empty body for job " + current.getJobId());
        }
        log.info("Copy detection result recovered by inquiry jobId={}", current.getJobId());
        applyDefiniteResult(current, result);
    }

    private void resendOnce(IdVerificationRecord current) {
        if (current.isCopyCheckResent()) {
            throw new RetainPendingException("Copy detection has no record after resend for job " + current.getJobId());
        }
        Optional<IdVerificationRecord> marked = repository.update(current, r -> r.setCopyCheckResent(true));
        if (marked.isEmpty()) {
            return;
        }
        IdVerificationRecord resending = marked.get();
        Optional<ActiveSession> session = webSessionService.findSession(resending.getSessionToken());
        Optional<EncryptedPayload> image = repository.findImage(resending.getJobId());
        if (session.isEmpty() || image.isEmpty()) {
            fail(resending, NextAction.NONE, session.isEmpty() ? ReasonCode.SESSION_EXPIRED : ReasonCode.IMAGE_EXPIRED);
            return;
        }
        String imageBase64 = Base64.getEncoder().encodeToString(webSessionService.decrypt(session.get(), image.get()));
        log.info("Copy detection has no record; resending once jobId={}", resending.getJobId());
        CopyDetectionResponse response;
        try {
            response = copyDetectionClient.analyze(resending.getTransactionId(), new CopyDetectionRequest(
                    resending.getTransactionId(), resending.getIdCardType().name(), imageBase64, resending.getDeviceInfo()));
        } catch (Exception ex) {
            if (ExternalCallOutcome.classify(ex) == ExternalCallOutcome.REJECTED) {
                reject(resending, ReasonCode.COPY_CHECK_REQUEST_REJECTED, null);
                return;
            }
            throw new RetainPendingException("Copy detection resend outcome unknown for job " + resending.getJobId());
        }
        if (response == null) {
            throw new RetainPendingException("Copy detection resend returned an empty body for job " + resending.getJobId());
        }
        applyDefiniteResult(resending, response);
    }

    /**
     * Records a definite result. If another consumer moved the job meanwhile (PEL reclaim), the result is applied to
     * the latest record while it is still awaiting a copy-check result; the delivery is never ACKed with the job left
     * pending.
     */
    private void applyDefiniteResult(IdVerificationRecord current, CopyDetectionResponse response) {
        CopyCheckVerdict verdict = classify(response);
        log.info("Copy detection verdict jobId={} verdict={} score={}",
                current.getJobId(), verdict, response.getRealScore());
        IdVerificationRecord target = current;
        for (int attempt = 0; attempt < MAX_APPLY_ATTEMPTS; attempt++) {
            if (applyVerdict(target, verdict, response)) {
                return;
            }
            Optional<IdVerificationRecord> latest = repository.find(current.getJobId());
            if (latest.isEmpty() || !isAwaitingResult(latest.get().getStatus())) {
                return;
            }
            target = latest.get();
        }
        throw new RetainPendingException("Could not record copy detection result for job " + current.getJobId());
    }

    private boolean applyVerdict(IdVerificationRecord target, CopyCheckVerdict verdict, CopyDetectionResponse response) {
        if (verdict == CopyCheckVerdict.REAL) {
            Optional<IdVerificationRecord> passed = repository.transition(target, VerificationStatus.COPY_CHECK_PASSED, r -> {
                r.setNextAction(NextAction.WAIT);
                r.setReasonCode(null);
                recordVerdict(r, verdict, response);
            });
            passed.ifPresent(r -> reconciliationRegistry.remove(properties.getCopyCheck().getReconcileKey(), r.getJobId()));
            return passed.isPresent();
        }
        return reject(target, verdict == CopyCheckVerdict.COPY ? ReasonCode.COPY_SUSPECTED : ReasonCode.COPY_CHECK_UNDETERMINED,
                r -> recordVerdict(r, verdict, response));
    }

    private static boolean isAwaitingResult(VerificationStatus status) {
        return status == VerificationStatus.COPY_CHECK_IN_PROGRESS || status == VerificationStatus.COPY_CHECK_RESULT_PENDING;
    }

    private CopyCheckVerdict classify(CopyDetectionResponse response) {
        if (!response.isSuccess()) {
            return CopyCheckVerdict.UNDETERMINED;
        }
        if (!response.isGenuine()) {
            return CopyCheckVerdict.COPY;
        }
        return response.getRealScore() >= properties.getPolicy().getMinRealScore()
                ? CopyCheckVerdict.REAL
                : CopyCheckVerdict.UNDETERMINED;
    }

    private void recordVerdict(IdVerificationRecord record, CopyCheckVerdict verdict, CopyDetectionResponse response) {
        record.setCopyCheckVerdict(verdict);
        record.setCopyCheckRealScore(response.getRealScore());
        record.setSpoofType(SpoofType.fromRaw(response.getSpoofType()));
    }

    private boolean reject(IdVerificationRecord current, ReasonCode reason, Consumer<IdVerificationRecord> extra) {
        Optional<IdVerificationRecord> rejected = repository.transition(current, VerificationStatus.COPY_CHECK_REJECTED, r -> {
            r.setNextAction(NextAction.RETAKE);
            r.setReasonCode(reason);
            r.setCompletedAt(clock.instant());
            if (extra != null) {
                extra.accept(r);
            }
        });
        if (rejected.isPresent()) {
            repository.deleteImage(current.getJobId());
            reconciliationRegistry.remove(properties.getCopyCheck().getReconcileKey(), current.getJobId());
        }
        return rejected.isPresent();
    }

    private void fail(IdVerificationRecord current, NextAction nextAction, ReasonCode reason) {
        Optional<IdVerificationRecord> failed = repository.transition(current, VerificationStatus.FAILED, r -> {
            r.setNextAction(nextAction);
            r.setReasonCode(reason);
            r.setCompletedAt(clock.instant());
        });
        if (failed.isPresent()) {
            if (nextAction != NextAction.RETRY) {
                repository.deleteImage(current.getJobId());
            }
            reconciliationRegistry.remove(properties.getCopyCheck().getReconcileKey(), current.getJobId());
            log.warn("Copy check failed jobId={} reason={}", current.getJobId(), reason);
        }
    }
}
