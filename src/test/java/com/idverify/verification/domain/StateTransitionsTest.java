package com.idverify.verification.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.idverify.config.JacksonConfig;
import com.idverify.support.InMemoryIdVerificationStateRepository;
import com.idverify.support.MutableClock;
import com.idverify.verification.config.IdVerificationProperties;
import java.time.Instant;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class StateTransitionsTest {

    @Test
    void terminalStatusesHaveNoOutgoingTransitions() {
        EnumSet<VerificationStatus> terminal = EnumSet.noneOf(VerificationStatus.class);
        for (VerificationStatus status : VerificationStatus.values()) {
            if (status.isTerminal()) {
                terminal.add(status);
            }
        }
        assertThat(terminal).containsExactlyInAnyOrder(
                VerificationStatus.COPY_CHECK_REJECTED,
                VerificationStatus.AUTH_FAILED,
                VerificationStatus.REGISTRATION_FAILED,
                VerificationStatus.REGISTRATION_UNRESOLVED,
                VerificationStatus.AUTH_SUCCEEDED);
    }

    @Test
    void keyEdgesFollowTheTargetProcess() {
        assertThat(StateTransitions.isAllowed(VerificationStatus.COPY_CHECK_IN_PROGRESS,
                VerificationStatus.COPY_CHECK_RESULT_PENDING)).isTrue();
        assertThat(StateTransitions.isAllowed(VerificationStatus.COPY_CHECK_RESULT_PENDING,
                VerificationStatus.COPY_CHECK_PASSED)).isTrue();
        assertThat(StateTransitions.isAllowed(VerificationStatus.AUTHENTICITY_CHECK_ERROR,
                VerificationStatus.AUTHENTICITY_CHECK_IN_PROGRESS)).isTrue();
        assertThat(StateTransitions.isAllowed(VerificationStatus.REGISTRATION_IN_PROGRESS,
                VerificationStatus.REGISTRATION_PENDING)).isTrue();

        assertThat(StateTransitions.isAllowed(VerificationStatus.COPY_CHECK_RESULT_PENDING,
                VerificationStatus.COPY_CHECK_IN_PROGRESS)).as("pending must not be blindly re-sent").isFalse();
        assertThat(StateTransitions.isAllowed(VerificationStatus.AUTHENTICITY_CHECK_ERROR,
                VerificationStatus.AUTH_FAILED)).as("communication error is never FAKE").isFalse();
        assertThat(StateTransitions.isAllowed(VerificationStatus.OCR_COMPLETED,
                VerificationStatus.REGISTRATION_IN_PROGRESS)).isFalse();
    }

    @Test
    void repositoryRejectsIllegalTransitionsAndStaleVersions() {
        IdVerificationProperties properties = new IdVerificationProperties();
        InMemoryIdVerificationStateRepository repository = new InMemoryIdVerificationStateRepository(
                new JacksonConfig().objectMapper(), properties, new MutableClock(Instant.EPOCH));
        IdVerificationRecord record = new IdVerificationRecord();
        record.setJobId("job-1");
        record.setStatus(VerificationStatus.RECEIVED);
        repository.create(record);

        assertThatThrownBy(() -> repository.transition(record, VerificationStatus.OCR_COMPLETED, r -> { }))
                .isInstanceOf(IllegalStateException.class);

        IdVerificationRecord next = repository.transition(record, VerificationStatus.COPY_CHECK_IN_PROGRESS, r -> { })
                .orElseThrow();
        assertThat(next.getVersion()).isEqualTo(1);

        assertThat(repository.transition(record, VerificationStatus.FAILED, r -> { })).as("stale version").isEmpty();
        assertThat(repository.get("job-1").getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_IN_PROGRESS);
    }
}
