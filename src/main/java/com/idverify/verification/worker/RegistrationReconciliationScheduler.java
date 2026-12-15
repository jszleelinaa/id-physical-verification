package com.idverify.verification.worker;

import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.service.RegistrationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "id-verification.registration.scheduler", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class RegistrationReconciliationScheduler {

    private static final Logger log = LoggerFactory.getLogger(RegistrationReconciliationScheduler.class);

    private final RegistrationService registrationService;
    private final IdVerificationProperties properties;

    public RegistrationReconciliationScheduler(RegistrationService registrationService, IdVerificationProperties properties) {
        this.registrationService = registrationService;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${id-verification.registration.scheduler.fixed-delay-ms:30000}")
    public void reconcileDueRegistrations() {
        try {
            int processed = registrationService.reconcileDue(properties.getRegistration().getScheduler().getBatchSize());
            if (processed > 0) {
                log.info("Registration reconciliation processed {} job(s)", processed);
            }
        } catch (Exception ex) {
            log.error("Registration reconciliation sweep failed", ex);
        }
    }
}
