package com.pte.itembank.internal.generation.live;

import com.pte.itembank.internal.generation.domain.JobStatus;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJob;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A stream opened after the server forgot a job's run must not wait for a run that will never come. */
class GenerationLiveSubscriptionsTest {

    private static final Instant T0 = Instant.parse("2026-12-24T12:00:00Z");

    private final LiveJobRegistry registry = new LiveJobRegistry(Clock.fixed(T0, ZoneOffset.UTC));
    private final GenerationJobRepository jobs = mock(GenerationJobRepository.class);
    private final GenerationLiveSubscriptions subscriptions = new GenerationLiveSubscriptions(registry, jobs, 60_000);

    @ParameterizedTest
    @EnumSource(value = JobStatus.class, names = {"COMPLETED", "FAILED", "CANCELLED"})
    void aJobThatEndedWhileNoRunIsHeldEndsTheStreamAtOnce(JobStatus status) {
        UUID jobId = jobWith(status);

        subscriptions.subscribe(jobId);

        assertThat(registry.open(jobId).isFinished()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = JobStatus.class, names = {"QUEUED", "RUNNING", "PAUSING", "CANCELLING"})
    void aJobStillGoingKeepsItsStreamOpenForTheRun(JobStatus status) {
        UUID jobId = jobWith(status);

        subscriptions.subscribe(jobId);

        assertThat(registry.open(jobId).isFinished()).isFalse();
    }

    @Test
    void aRunStillInMemoryIsKeptAsTheWorkerLeftIt() {
        UUID jobId = jobWith(JobStatus.COMPLETED);
        LiveJob running = registry.start(jobId);
        running.stage(0, "GENERATING", T0);

        subscriptions.subscribe(jobId);

        // The worker finishes it with its last events; the watcher only reads.
        assertThat(registry.open(jobId).isFinished()).isFalse();
    }

    @Test
    void anUnknownJobKeepsTheStreamOpen() {
        UUID jobId = UUID.randomUUID();
        when(jobs.findByPublicIdAndDeletedFalse(jobId)).thenReturn(Optional.empty());

        subscriptions.subscribe(jobId);

        assertThat(registry.open(jobId).isFinished()).isFalse();
    }

    private UUID jobWith(JobStatus status) {
        UUID jobId = UUID.randomUUID();
        QuestionGenerationJob job = mock(QuestionGenerationJob.class);
        when(job.getStatus()).thenReturn(status);
        when(jobs.findByPublicIdAndDeletedFalse(jobId)).thenReturn(Optional.of(job));
        return jobId;
    }
}
