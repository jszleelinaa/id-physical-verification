package com.idverify.verification.service;

import com.idverify.exception.VerificationNotFoundException;
import com.idverify.session.ActiveSession;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.repository.IdVerificationStateRepository;
import org.springframework.stereotype.Component;

/**
 * Loads a job for the session's user. A job owned by someone else is reported as not found (404) so job ids
 * cannot be probed.
 */
@Component
public class JobAccessService {

    private final IdVerificationStateRepository repository;

    public JobAccessService(IdVerificationStateRepository repository) {
        this.repository = repository;
    }

    public IdVerificationRecord loadOwned(String jobId, ActiveSession session) {
        return repository.find(jobId)
                .filter(record -> session.getUserId().equals(record.getUserId()))
                .orElseThrow(() -> new VerificationNotFoundException(jobId));
    }
}
