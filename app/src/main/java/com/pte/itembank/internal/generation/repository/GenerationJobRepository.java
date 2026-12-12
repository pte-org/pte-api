package com.pte.itembank.internal.generation.repository;

import com.pte.itembank.internal.generation.domain.JobStatus;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Every state change is a conditional bulk update guarded by the owning worker or the expected state, so a
 * cancel request, a lease renewal and the worker's progress can never overwrite one another.
 */
public interface GenerationJobRepository extends JpaRepository<QuestionGenerationJob, Long> {

    String JOB = "com.pte.itembank.internal.generation.domain.QuestionGenerationJob";
    String ITEM = "com.pte.itembank.internal.generation.domain.QuestionGenerationJobItem";
    String STATUS = "com.pte.itembank.internal.generation.domain.JobStatus";
    String STAGE = "com.pte.itembank.internal.generation.domain.ItemStage";

    Optional<QuestionGenerationJob> findByPublicIdAndDeletedFalse(UUID publicId);

    Page<QuestionGenerationJob> findByDeletedFalse(Pageable pageable);

    Page<QuestionGenerationJob> findByRequestedByUserPublicIdAndDeletedFalse(UUID requestedBy, Pageable pageable);

    /** The job list without batch children (they are shown inside their batch). */
    Page<QuestionGenerationJob> findByBatchIdIsNullAndDeletedFalse(Pageable pageable);

    Page<QuestionGenerationJob> findByRequestedByUserPublicIdAndBatchIdIsNullAndDeletedFalse(UUID requestedBy,
                                                                                            Pageable pageable);

    boolean existsByRequestedByUserPublicIdAndStatusIn(UUID requestedBy, Collection<JobStatus> statuses);

    boolean existsByRequestedByUserPublicIdAndSaveQuestionsTrueAndStatusIn(UUID requestedBy,
                                                                          Collection<JobStatus> statuses);

    /**
     * Quota usage. A job cancelled before it ever started (a batch child stopped by cancel or a fatal failure, or a
     * queued job cancelled) is refunded; a job that started counts in full, even for items that failed.
     */
    String NOT_REFUNDED = " and not (j.status = " + STATUS + ".CANCELLED and j.startedAt is null)";

    @Query("select coalesce(sum(j.requestedCount), 0) from " + JOB + " j where j.createdAt >= :since" + NOT_REFUNDED)
    long sumRequestedSince(@Param("since") Instant since);

    @Query("select coalesce(sum(j.requestedCount), 0) from " + JOB
            + " j where j.requestedByUserPublicId = :user and j.createdAt >= :since" + NOT_REFUNDED)
    long sumRequestedSinceByUser(@Param("user") UUID user, @Param("since") Instant since);

    /** Serializes submissions so the global caps cannot be exceeded by concurrent requests (released at commit). */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(:key)) as locked", nativeQuery = true)
    Integer lockSubmissions(@Param("key") long key);

    /** Serializes claims across instances so the concurrency cap is checked and taken atomically (released at commit). */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(:key)) as locked", nativeQuery = true)
    Integer lockClaims(@Param("key") long key);

    /**
     * A job whose worker died (lease expired). Plain select: claimers are serialized by {@link #lockClaims} and every
     * later change is a guarded update, so no job row lock is held before a batch row lock (batch-first lock order).
     */
    @Query(value = """
            select id from question_generation_jobs
            where deleted = false and status in ('RUNNING', 'CANCELLING', 'PAUSING') and lease_until < :now
            order by lease_until
            limit 1
            """, nativeQuery = true)
    List<Long> findNextResumable(@Param("now") Instant now);

    /**
     * The next queued job: standalone and preview jobs first, then the child of the batch holding the fewest live
     * leases (so free slots are shared out between batches instead of going to the oldest one), then batch and run
     * order.
     */
    @Query(value = """
            select q.id from question_generation_jobs q
            where q.deleted = false and q.status = 'QUEUED'
            order by (q.batch_id is not null),
                     (select count(*) from question_generation_jobs r
                      where r.batch_id = q.batch_id and r.deleted = false
                        and r.status in ('RUNNING', 'CANCELLING', 'PAUSING') and r.lease_until >= :now),
                     q.created_at, q.batch_seq, q.id
            limit 1
            """, nativeQuery = true)
    List<Long> findNextQueued(@Param("now") Instant now);

    /** Jobs a worker currently holds a live lease on: what the concurrency cap counts. */
    @Query("select count(j) from " + JOB + " j where j.deleted = false and j.status in (" + STATUS + ".RUNNING, "
            + STATUS + ".CANCELLING, " + STATUS + ".PAUSING) and j.leaseUntil >= :now")
    long countLiveLeases(@Param("now") Instant now);

    @Query("select j.batchId from " + JOB + " j where j.id = :id")
    List<Long> findBatchIdById(@Param("id") Long id);

    /** Questions of the given task types that the jobs of one batch run before the job at {@code seq}. */
    @Query("select coalesce(sum(j.requestedCount), 0) from " + JOB + " j where j.batchId = :batchId "
            + "and j.batchSeq < :seq and j.taskTypeKey in :taskTypeKeys")
    long sumRequestedCountBefore(@Param("batchId") Long batchId, @Param("seq") int seq,
                                 @Param("taskTypeKeys") java.util.Collection<String> taskTypeKeys);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".RUNNING, j.workerId = :workerId, "
            + "j.leaseUntil = :leaseUntil, j.startedAt = coalesce(j.startedAt, :now) "
            + "where j.id = :id and j.status in (" + STATUS + ".QUEUED, " + STATUS + ".RUNNING)")
    int markRunning(@Param("id") Long id, @Param("workerId") String workerId,
                    @Param("leaseUntil") Instant leaseUntil, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.leaseUntil = :leaseUntil where j.id = :id and j.workerId = :workerId "
            + "and j.status in (" + STATUS + ".RUNNING, " + STATUS + ".CANCELLING, " + STATUS + ".PAUSING)")
    int renewLease(@Param("id") Long id, @Param("workerId") String workerId,
                   @Param("leaseUntil") Instant leaseUntil);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".CANCELLED, j.finishedAt = :now "
            + "where j.publicId = :publicId and j.status in (" + STATUS + ".PENDING, " + STATUS + ".QUEUED)")
    int cancelQueued(@Param("publicId") UUID publicId, @Param("now") Instant now);

    List<QuestionGenerationJob> findByBatchIdOrderByBatchSeqAsc(Long batchId);

    boolean existsByBatchIdAndStatusIn(Long batchId, Collection<JobStatus> statuses);

    /**
     * Lets up to {@code limit} more children of the batch run: the PENDING children with the lowest seq become
     * QUEUED. Guarded on PENDING, so a repeated call never promotes a child twice nor touches a running one.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            update question_generation_jobs set status = 'QUEUED'
            where id in (select id from question_generation_jobs
                         where batch_id = :batchId and status = 'PENDING' and deleted = false
                           and held_at is null
                         order by batch_seq limit :limit)
              and status = 'PENDING' and held_at is null
            """, nativeQuery = true)
    int promoteNext(@Param("batchId") Long batchId, @Param("limit") int limit);

    long countByBatchIdAndStatusIn(Long batchId, Collection<JobStatus> statuses);

    /** Closes the children nobody holds (waiting or queued). started_at stays null, so their quota is refunded. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".CANCELLED, j.finishedAt = :now, "
            + "j.failureCode = :failureCode where j.batchId = :batchId and j.status in (" + STATUS + ".PENDING, "
            + STATUS + ".QUEUED)")
    int cancelPending(@Param("batchId") Long batchId, @Param("now") Instant now,
                      @Param("failureCode") String failureCode);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".CANCELLING "
            + "where j.publicId = :publicId and j.status in (" + STATUS + ".RUNNING, " + STATUS + ".CANCELLING, "
            + STATUS + ".PAUSING)")
    int markCancelling(@Param("publicId") UUID publicId);

    /** A pause asked of a running child; its worker stops it and hands it back to PENDING. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".PAUSING "
            + "where j.publicId = :publicId and j.status = " + STATUS + ".RUNNING")
    int markPausing(@Param("publicId") UUID publicId);

    /** Children queued but not claimed yet go back to waiting when their batch is paused. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".PENDING "
            + "where j.batchId = :batchId and j.status = " + STATUS + ".QUEUED")
    int requeueQueued(@Param("batchId") Long batchId);

    /**
     * The worker stopped a paused child: back to PENDING, lease dropped. started_at stays, so its questions keep
     * counting against the quota (only a child that never ran is refunded).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".PENDING, j.workerId = null, j.leaseUntil = null "
            + "where j.id = :id and j.workerId = :workerId and j.status = " + STATUS + ".PAUSING")
    int release(@Param("id") Long id, @Param("workerId") String workerId);

    /** A pause whose worker died: nobody is left to stop the job, so it goes back to waiting. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".PENDING, j.workerId = null, j.leaseUntil = null "
            + "where j.id = :id and j.status = " + STATUS + ".PAUSING")
    int releaseStalePausing(@Param("id") Long id);

    /** A cancel request whose worker died: nobody is left to honour it, so close the job. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".CANCELLED, j.finishedAt = :now, j.workerId = null "
            + "where j.id = :id and j.status = " + STATUS + ".CANCELLING")
    int finishStaleCancelling(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = :status, j.failureCode = :failureCode, j.finishedAt = :now "
            + "where j.id = :id and j.workerId = :workerId "
            + "and j.status in (" + STATUS + ".RUNNING, " + STATUS + ".CANCELLING, " + STATUS + ".PAUSING)")
    int finish(@Param("id") Long id, @Param("workerId") String workerId, @Param("status") JobStatus status,
               @Param("failureCode") String failureCode, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set "
            + "j.succeededCount = (select count(i) from " + ITEM + " i where i.jobId = j.id and i.stage in ("
            + STAGE + ".READY, " + STAGE + ".SAVED)), "
            + "j.failedCount = (select count(i) from " + ITEM + " i where i.jobId = j.id and i.stage = "
            + STAGE + ".FAILED) where j.id = :id")
    int refreshCounters(@Param("id") Long id);

    /** Status of the job when {@code workerId} still holds its lease; empty when the lease was lost. */
    @Query("select j.status from " + JOB + " j where j.id = :id and j.workerId = :workerId "
            + "and j.status in (" + STATUS + ".RUNNING, " + STATUS + ".CANCELLING, " + STATUS + ".PAUSING)")
    List<JobStatus> statusIfLeaseHeld(@Param("id") Long id, @Param("workerId") String workerId);

    /** Children waiting at a step for Continue: they keep their place, so they count against the parallel runs. */
    long countByBatchIdAndStatusAndHeldAtIsNotNull(Long batchId, JobStatus status);

    @Query("select j.stepByStep from " + JOB + " j where j.id = :id")
    boolean isStepByStep(@Param("id") Long id);

    /** The job stops at a step and waits for Continue, as a PENDING job that keeps its place; the lease is dropped. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".PENDING, j.workerId = null, j.leaseUntil = null, "
            + "j.heldAt = :now, j.heldStage = :stage where j.id = :id and j.workerId = :workerId and j.status = "
            + STATUS + ".RUNNING")
    int hold(@Param("id") Long id, @Param("workerId") String workerId, @Param("stage") String stage,
             @Param("now") Instant now);

    /** A Continue that came before the job reached {@code stage}: used up here, so the job does not stop. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.continueStage = null where j.id = :id and j.continueStage = :stage")
    int useEarlyContinue(@Param("id") Long id, @Param("stage") String stage);

    /**
     * A new round of a question: a Continue kept for a step of the round before (a review that failed and was
     * rewritten) must not let a later step of the new round go by without its stop.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.continueStage = null where j.id = :id and j.continueStage is not null")
    int clearEarlyContinue(@Param("id") Long id);

    /** Continue for a job waiting at {@code stage}: it is queued to go on from there. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".QUEUED, j.heldAt = null, j.heldStage = null, "
            + "j.continueStage = null where j.id = :id and j.status = " + STATUS + ".PENDING and j.heldAt is not null "
            + "and j.heldStage = :stage")
    int continueHeld(@Param("id") Long id, @Param("stage") String stage);

    /** Continue for a step the running job has not reached yet. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.continueStage = :stage where j.id = :id and j.status = " + STATUS + ".RUNNING")
    int continueEarly(@Param("id") Long id, @Param("stage") String stage);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.stepByStep = :on where (j.id = :id or j.batchId = :batchId) and j.status in ("
            + STATUS + ".PENDING, " + STATUS + ".QUEUED, " + STATUS + ".RUNNING, " + STATUS + ".PAUSING)")
    int setStepByStep(@Param("id") Long id, @Param("batchId") Long batchId, @Param("on") boolean on);

    /** Step by step turned off: every job waiting at a step goes on. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".QUEUED, j.heldAt = null, j.heldStage = null, "
            + "j.continueStage = null where (j.id = :id or j.batchId = :batchId) and j.status = " + STATUS
            + ".PENDING and j.heldAt is not null")
    int continueAllHeld(@Param("id") Long id, @Param("batchId") Long batchId);

    /** Jobs waiting at a step since before {@code cutoff}: they expire like a paused batch. */
    @Query("select j.id from " + JOB + " j where j.status = " + STATUS + ".PENDING and j.heldAt < :cutoff")
    List<Long> findHeldBefore(@Param("cutoff") Instant cutoff);

    /** Continue while the batch is paused: the job no longer waits at its step, and runs when the batch resumes. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.heldAt = null, j.heldStage = null, j.continueStage = null where (j.id = :id "
            + "or j.batchId = :batchId) and j.status = " + STATUS + ".PENDING and j.heldAt is not null "
            + "and (:stage is null or j.heldStage = :stage)")
    int unhold(@Param("id") Long id, @Param("batchId") Long batchId, @Param("stage") String stage);

    /** A cancel after the server finished: a finished child with a discarded question reads as cancelled. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + JOB + " j set j.status = " + STATUS + ".CANCELLED where j.batchId = :batchId and j.status in ("
            + STATUS + ".COMPLETED, " + STATUS + ".FAILED) and exists (select i.id from " + ITEM
            + " i where i.jobId = j.id and i.stage = " + STAGE + ".CANCELLED)")
    int cancelFinishedWithCancelledItems(@Param("batchId") Long batchId);
}
