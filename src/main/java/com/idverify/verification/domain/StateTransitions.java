package com.idverify.verification.domain;

import static com.idverify.verification.domain.VerificationStatus.AUTHENTICITY_CHECK_ERROR;
import static com.idverify.verification.domain.VerificationStatus.AUTHENTICITY_CHECK_IN_PROGRESS;
import static com.idverify.verification.domain.VerificationStatus.AUTH_FAILED;
import static com.idverify.verification.domain.VerificationStatus.AUTH_SUCCEEDED;
import static com.idverify.verification.domain.VerificationStatus.COPY_CHECK_IN_PROGRESS;
import static com.idverify.verification.domain.VerificationStatus.COPY_CHECK_PASSED;
import static com.idverify.verification.domain.VerificationStatus.COPY_CHECK_REJECTED;
import static com.idverify.verification.domain.VerificationStatus.COPY_CHECK_RESULT_PENDING;
import static com.idverify.verification.domain.VerificationStatus.FAILED;
import static com.idverify.verification.domain.VerificationStatus.OCR_COMPLETED;
import static com.idverify.verification.domain.VerificationStatus.OCR_FAILED;
import static com.idverify.verification.domain.VerificationStatus.OCR_IN_PROGRESS;
import static com.idverify.verification.domain.VerificationStatus.RECEIVED;
import static com.idverify.verification.domain.VerificationStatus.REGISTRATION_FAILED;
import static com.idverify.verification.domain.VerificationStatus.REGISTRATION_IN_PROGRESS;
import static com.idverify.verification.domain.VerificationStatus.REGISTRATION_PENDING;
import static com.idverify.verification.domain.VerificationStatus.REGISTRATION_UNRESOLVED;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The single source of truth for allowed job state transitions. Statuses without outgoing edges are terminal.
 * Field-only updates that keep the same status are always allowed and are not listed here.
 */
public final class StateTransitions {

    private static final Map<VerificationStatus, Set<VerificationStatus>> ALLOWED = new EnumMap<>(VerificationStatus.class);

    static {
        allow(RECEIVED, COPY_CHECK_IN_PROGRESS, FAILED);
        allow(COPY_CHECK_IN_PROGRESS, COPY_CHECK_PASSED, COPY_CHECK_REJECTED, COPY_CHECK_RESULT_PENDING, FAILED);
        allow(COPY_CHECK_RESULT_PENDING, COPY_CHECK_PASSED, COPY_CHECK_REJECTED, FAILED);
        allow(COPY_CHECK_PASSED, OCR_IN_PROGRESS, FAILED);
        allow(OCR_IN_PROGRESS, OCR_COMPLETED, OCR_FAILED, FAILED);
        allow(OCR_FAILED, OCR_IN_PROGRESS);
        allow(OCR_COMPLETED, AUTHENTICITY_CHECK_IN_PROGRESS);
        allow(AUTHENTICITY_CHECK_IN_PROGRESS, AUTH_FAILED, AUTHENTICITY_CHECK_ERROR, REGISTRATION_IN_PROGRESS);
        allow(AUTHENTICITY_CHECK_ERROR, AUTHENTICITY_CHECK_IN_PROGRESS);
        allow(REGISTRATION_IN_PROGRESS, AUTH_SUCCEEDED, REGISTRATION_FAILED, REGISTRATION_PENDING);
        allow(REGISTRATION_PENDING, AUTH_SUCCEEDED, REGISTRATION_FAILED, REGISTRATION_UNRESOLVED);
        allow(FAILED, RECEIVED);
        allow(COPY_CHECK_REJECTED);
        allow(AUTH_FAILED);
        allow(REGISTRATION_FAILED);
        allow(REGISTRATION_UNRESOLVED);
        allow(AUTH_SUCCEEDED);
    }

    private StateTransitions() {
    }

    public static boolean isAllowed(VerificationStatus from, VerificationStatus to) {
        return from == to || allowedFrom(from).contains(to);
    }

    public static Set<VerificationStatus> allowedFrom(VerificationStatus from) {
        return ALLOWED.getOrDefault(from, Collections.emptySet());
    }

    private static void allow(VerificationStatus from, VerificationStatus... targets) {
        Set<VerificationStatus> set = EnumSet.noneOf(VerificationStatus.class);
        Collections.addAll(set, targets);
        ALLOWED.put(from, Collections.unmodifiableSet(set));
    }
}
