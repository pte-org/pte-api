package com.pte.itembank.internal.generation.worker;

import com.pte.itembank.internal.generation.batch.BatchChainingService;
import com.pte.itembank.internal.generation.config.GenerationLimits;
import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.domain.JobStatus;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJob;
import com.pte.itembank.internal.generation.pipeline.JobClaim;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.itembank.internal.generation.media.BatchPosition;
import com.pte.itembank.internal.generation.repository.GenerationBatchRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The only place a worker takes, keeps and gives back a job. Every method is one short transaction: the job is
 * owned through {@code worker_id} plus {@code lease_until}, never through a lock held while a provider is called.
 */
@Service
public class JobLeaseService {

    /** The task types whose questions are spoken: only they take a place in the batch's sequence of voices. */
    private static final List<String> SPOKEN_TASK_TYPES = Arrays.stream(PteTaskType.values())
            .filter(PteTaskType::requiresAudioPrompt).map(Enum::name).toList();

    private final GenerationJobRepository jobs;
    private final GenerationJobItemRepository items;
    private final GenerationBatchRepository batches;
    private final GenerationLimits limits;
    private final QuestionGenerationProperties properties;
    private final BatchChainingService chaining;
    private final Clock clock;

    public JobLeaseService(GenerationJobRepository jobs, GenerationJobItemRepository items,
                           GenerationBatchRepository batches, GenerationLimits limits,
                           QuestionGenerationProperties properties, BatchChainingService chaining, Clock clock) {
        this.chaining = chaining;
        this.jobs = jobs;
        this.items = items;
        this.batches = batches;
        this.limits = limits;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Takes a job for this worker, under the claim advisory lock so the concurrency cap holds across instances.
     * A job whose worker died is always resumed first, even at the cap (it replaces a dead lease); a cancel request
     * whose worker died is closed instead. Otherwise, below the cap, the next queued job is taken: standalone and
     * preview jobs before batch children.
     */
    @Transactional
    public Optional<JobClaim> claimNext(String workerId) {
        Instant now = clock.instant();
        jobs.lockClaims(QuestionGenerationConstants.CLAIM_ADVISORY_LOCK_KEY);
        List<Long> resumable = jobs.findNextResumable(now);
        if (!resumable.isEmpty()) {
            return resume(resumable.get(0), workerId, now);
        }
        if (jobs.countLiveLeases(now) >= limits.maxConcurrentJobs()) {
            return Optional.empty();
        }
        List<Long> queued = jobs.findNextQueued(now);
        if (queued.isEmpty()) {
            return Optional.empty();
        }
        Long batchId = lockBatchOf(queued.get(0));
        QuestionGenerationJob job = jobs.findById(queued.get(0)).orElseThrow();
        // Guarded: a cancel that won since the select leaves the job not QUEUED, so nothing is claimed.
        if (job.getStatus() != JobStatus.QUEUED || jobs.markRunning(job.getId(), workerId, leaseEnd(now), now) == 0) {
            return Optional.empty();
        }
        if (batchId != null) {
            batches.markRunning(batchId, now);
        }
        return Optional.of(claimOf(job, workerId));
    }

    /** Separate transaction on purpose: the renewal commits before the slow provider call that follows it. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean renewLease(JobClaim claim) {
        return jobs.renewLease(claim.jobId(), claim.workerId(), leaseEnd(clock.instant())) > 0;
    }

    @Transactional(readOnly = true)
    public LeaseState leaseState(JobClaim claim) {
        List<JobStatus> held = jobs.statusIfLeaseHeld(claim.jobId(), claim.workerId());
        if (held.isEmpty()) {
            return LeaseState.LOST;
        }
        return switch (held.get(0)) {
            case CANCELLING -> LeaseState.CANCEL_REQUESTED;
            case PAUSING -> LeaseState.PAUSE_REQUESTED;
            default -> LeaseState.HELD;
        };
    }

    /**
     * Hands a paused job back: its unfinished questions start over later (QUEUED), the job waits again (PENDING)
     * without a lease, and its batch becomes PAUSED once no child holds a lease. Batch row first, like finish.
     */
    @Transactional
    public void release(JobClaim claim) {
        Long batchId = lockBatchOf(claim.jobId());
        items.requeueOpen(claim.jobId(), clock.instant());
        jobs.refreshCounters(claim.jobId());
        if (jobs.release(claim.jobId(), claim.workerId()) == 1 && batchId != null) {
            chaining.onChildPaused(batchId);
        }
    }

    /**
     * Step by step: the job stops at {@code stage} and waits for Continue as a PENDING job that keeps its place in the
     * batch. Its unfinished question keeps its checkpoint. False when the job is no longer simply running (a pause or a
     * cancel came first, or the lease was lost).
     */
    @Transactional
    public boolean hold(JobClaim claim, String stage) {
        lockBatchOf(claim.jobId());
        if (jobs.hold(claim.jobId(), claim.workerId(), stage, clock.instant()) == 0) {
            return false;
        }
        items.requeueOpen(claim.jobId(), clock.instant());
        jobs.refreshCounters(claim.jobId());
        return true;
    }

    /**
     * Closes the job. A pending cancel request always wins; otherwise {@code requested} is used, and when it is null
     * the job is COMPLETED if at least one question was saved and FAILED if none was. A batch child locks its batch
     * row first and, only when its guarded update succeeded (a lost lease never chains), lets the batch move on.
     */
    @Transactional
    public void finish(JobClaim claim, JobStatus requested, String failureCode) {
        Long batchId = lockBatchOf(claim.jobId());
        jobs.refreshCounters(claim.jobId());
        QuestionGenerationJob job = jobs.findById(claim.jobId()).orElseThrow();
        JobStatus status;
        if (job.getStatus() == JobStatus.CANCELLING) {
            status = JobStatus.CANCELLED;
        } else if (requested != null) {
            status = requested;
        } else {
            status = job.getSucceededCount() > 0 ? JobStatus.COMPLETED : JobStatus.FAILED;
        }
        if (jobs.finish(claim.jobId(), claim.workerId(), status, failureCode, clock.instant()) == 1
                && batchId != null) {
            chaining.onChildTerminal(batchId, claim.jobId());
        }
    }

    private Optional<JobClaim> resume(Long jobId, String workerId, Instant now) {
        QuestionGenerationJob job = jobs.findById(jobId).orElseThrow();
        if (job.getStatus() == JobStatus.CANCELLING) {
            Long batchId = lockBatchOf(jobId);
            items.cancelOpenUnleased(jobId, now);
            int closed = jobs.finishStaleCancelling(jobId, now);
            jobs.refreshCounters(jobId);
            if (closed == 1 && batchId != null) {
                chaining.onChildTerminal(batchId, jobId);
            }
            return Optional.empty();
        }
        if (job.getStatus() == JobStatus.PAUSING) {
            // A pause whose worker died: nobody is left to stop the job, so it goes back to waiting.
            Long batchId = lockBatchOf(jobId);
            items.requeueOpen(jobId, now);
            if (jobs.releaseStalePausing(jobId) == 1 && batchId != null) {
                chaining.onChildPaused(batchId);
            }
            return Optional.empty();
        }
        if (jobs.markRunning(job.getId(), workerId, leaseEnd(now), now) == 0) {
            return Optional.empty();
        }
        return Optional.of(claimOf(job, workerId));
    }

    /**
     * Locks the batch row of a batch child and returns its id (null for a standalone job). Batch row first, then the
     * job rows, on every path (claim, finish, stale cancel, batch cancel), so they cannot deadlock.
     */
    private Long lockBatchOf(Long jobId) {
        List<Long> found = jobs.findBatchIdById(jobId);
        Long batchId = found.isEmpty() ? null : found.get(0);
        if (batchId != null) {
            batches.findByIdForUpdate(batchId);
        }
        return batchId;
    }

    private JobClaim claimOf(QuestionGenerationJob job, String workerId) {
        return new JobClaim(job.getId(), job.getPublicId(), job.getRequestedByUserPublicId(), job.getTaskTypeKey(),
                job.getCefrLevel(), job.getPool(), job.getTopicHint(), workerId, job.isSaveQuestions(),
                job.getImageKind(), batchPositionOf(job));
    }

    /**
     * Where the job's questions stand among the batch's spoken questions (null for a job outside a batch). Counted from
     * the requested counts and sequence numbers, which are fixed when the job is created, so a job that runs again
     * gets the same position and the same voice.
     */
    private BatchPosition batchPositionOf(QuestionGenerationJob job) {
        if (job.getBatchId() == null || job.getBatchSeq() == null) {
            return null;
        }
        return batches.findById(job.getBatchId())
                .map(batch -> new BatchPosition(batch.getPublicId().getLeastSignificantBits(),
                        (int) jobs.sumRequestedCountBefore(job.getBatchId(), job.getBatchSeq(), SPOKEN_TASK_TYPES)))
                .orElse(null);
    }

    private Instant leaseEnd(Instant now) {
        return now.plus(properties.getWorker().getLeaseDuration());
    }
}
