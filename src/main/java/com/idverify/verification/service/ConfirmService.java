package com.idverify.verification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.client.core.CoreSystemFeignClient;
import com.idverify.client.core.dto.AuthenticityCheckPayload;
import com.idverify.client.core.dto.AuthenticityCheckResultPayload;
import com.idverify.client.core.dto.CoreEncryptedRequest;
import com.idverify.client.core.dto.CoreEncryptedResponse;
import com.idverify.common.crypto.DamoJsonCodec;
import com.idverify.exception.InvalidRequestException;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.session.ActiveSession;
import com.idverify.session.WebSessionService;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.IdentityFields;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.ConfirmInput;
import com.idverify.verification.dto.IdVerificationConfirmRequest;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.repository.IdVerificationStateRepository;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Step 7-8: user-confirmed values -> core authenticity check -> registration.
 * A communication failure is always {@code AUTHENTICITY_CHECK_ERROR}; only an explicit FAKE verdict fails the user.
 */
@Service
public class ConfirmService {

    private static final Logger log = LoggerFactory.getLogger(ConfirmService.class);

    private final JobAccessService jobAccessService;
    private final WebSessionService webSessionService;
    private final IdVerificationStateRepository repository;
    private final ConfirmInputValidator validator;
    private final CoreSystemFeignClient coreSystemClient;
    private final RegistrationService registrationService;
    private final DamoJsonCodec damoJsonCodec;
    private final ObjectMapper objectMapper;
    private final IdVerificationProperties properties;
    private final Clock clock;

    public ConfirmService(
            JobAccessService jobAccessService,
            WebSessionService webSessionService,
            IdVerificationStateRepository repository,
            ConfirmInputValidator validator,
            CoreSystemFeignClient coreSystemClient,
            RegistrationService registrationService,
            DamoJsonCodec damoJsonCodec,
            ObjectMapper objectMapper,
            IdVerificationProperties properties,
            Clock clock) {
        this.jobAccessService = jobAccessService;
        this.webSessionService = webSessionService;
        this.repository = repository;
        this.validator = validator;
        this.coreSystemClient = coreSystemClient;
        this.registrationService = registrationService;
        this.damoJsonCodec = damoJsonCodec;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    public IdVerificationStatusResponse confirm(
            String sessionToken,
            String userId,
            String jobId,
            IdVerificationConfirmRequest request) {
        ActiveSession session = webSessionService.requireSessionForUser(sessionToken, userId);
        IdVerificationRecord record = recoverStaleCheck(jobAccessService.loadOwned(jobId, session));
        if (record.getStatus() != VerificationStatus.OCR_COMPLETED
                && record.getStatus() != VerificationStatus.AUTHENTICITY_CHECK_ERROR) {
            throw new InvalidVerificationStateException(jobId, record.getStatus().name(), "confirm");
        }

        ConfirmInput input = parse(webSessionService.decrypt(session, request.getEncryptedInput()));
        IdentityFields confirmed = validator.validate(input, record.getIdCardType());
        String encryptedConfirmed = damoJsonCodec.encrypt(confirmed);

        IdVerificationRecord inProgress = repository.transition(record, VerificationStatus.AUTHENTICITY_CHECK_IN_PROGRESS, r -> {
            r.setNextAction(NextAction.WAIT);
            r.setReasonCode(null);
            r.setEncryptedConfirmedFields(encryptedConfirmed);
            r.setConfirmAttempts(r.getConfirmAttempts() + 1);
        }).orElseThrow(() -> new InvalidVerificationStateException(jobId, record.getStatus().name(), "confirm"));

        return IdVerificationStatusResponse.from(checkAuthenticity(inProgress, confirmed), null);
    }

    /**
     * Recovers a job whose confirm request died during the authenticity call.
     */
    public Optional<IdVerificationRecord> markCheckError(IdVerificationRecord inProgress) {
        return repository.transition(inProgress, VerificationStatus.AUTHENTICITY_CHECK_ERROR, r -> {
            r.setNextAction(NextAction.RETRY_CONFIRM);
            r.setReasonCode(ReasonCode.AUTHENTICITY_CHECK_COMMUNICATION_ERROR);
        });
    }

    private IdVerificationRecord recoverStaleCheck(IdVerificationRecord record) {
        if (record.getStatus() != VerificationStatus.AUTHENTICITY_CHECK_IN_PROGRESS || record.getStatusChangedAt() == null
                || !record.getStatusChangedAt().plus(properties.getPolicy().getInProgressStaleAfter()).isBefore(clock.instant())) {
            return record;
        }
        return markCheckError(record).orElse(record);
    }

    private IdVerificationRecord checkAuthenticity(IdVerificationRecord inProgress, IdentityFields confirmed) {
        String verdict;
        try {
            AuthenticityCheckPayload payload = new AuthenticityCheckPayload(inProgress.getIdCardType().name(),
                    confirmed.getName(), confirmed.getResidentRegistrationNumber(), confirmed.getIssueDate(),
                    confirmed.getDriverLicenseNumber());
            CoreEncryptedResponse response = coreSystemClient.checkAuthenticity(
                    new CoreEncryptedRequest(inProgress.getTransactionId(), damoJsonCodec.encrypt(payload)));
            verdict = extractVerdict(response);
        } catch (Exception ex) {
            log.warn("Authenticity check communication error jobId={}: {}", inProgress.getJobId(), ex.getMessage());
            verdict = null;
        }

        if (AuthenticityCheckResultPayload.GENUINE.equals(verdict)) {
            log.info("Authenticity verdict jobId={} verdict=GENUINE", inProgress.getJobId());
            Optional<IdVerificationRecord> registering = repository.transition(
                    inProgress, VerificationStatus.REGISTRATION_IN_PROGRESS, r -> {
                        r.setNextAction(NextAction.WAIT);
                        r.setReasonCode(null);
                    });
            return registering.map(registrationService::register).orElseGet(() -> reload(inProgress));
        }
        if (AuthenticityCheckResultPayload.FAKE.equals(verdict)) {
            log.info("Authenticity verdict jobId={} verdict=FAKE", inProgress.getJobId());
            return repository.transition(inProgress, VerificationStatus.AUTH_FAILED, r -> {
                r.setNextAction(NextAction.NONE);
                r.setReasonCode(ReasonCode.AUTHENTICITY_FAKE);
                r.setCompletedAt(clock.instant());
                r.clearSensitiveFields();
            }).orElseGet(() -> reload(inProgress));
        }
        return markCheckError(inProgress).orElseGet(() -> reload(inProgress));
    }

    private String extractVerdict(CoreEncryptedResponse response) {
        if (response == null || !response.isSuccess() || response.getEncryptedPayload() == null) {
            log.warn("Authenticity check returned no usable result resultCode={}",
                    response == null ? null : response.getResultCode());
            return null;
        }
        return damoJsonCodec.decrypt(response.getEncryptedPayload(), AuthenticityCheckResultPayload.class).getVerdict();
    }

    private ConfirmInput parse(byte[] json) {
        try {
            return objectMapper.readValue(json, ConfirmInput.class);
        } catch (Exception ex) {
            throw new InvalidRequestException("Decrypted confirm input is not valid JSON.");
        }
    }

    private IdVerificationRecord reload(IdVerificationRecord fallback) {
        return repository.find(fallback.getJobId()).orElse(fallback);
    }
}
