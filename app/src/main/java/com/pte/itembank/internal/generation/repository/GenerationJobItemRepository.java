package com.pte.itembank.internal.generation.repository;

import com.pte.itembank.internal.generation.domain.ItemStage;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJobItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static com.pte.itembank.internal.generation.repository.GenerationJobRepository.ITEM;
import static com.pte.itembank.internal.generation.repository.GenerationJobRepository.JOB;
import static com.pte.itembank.internal.generation.repository.GenerationJobRepository.STAGE;
import static com.pte.itembank.internal.generation.repository.GenerationJobRepository.STATUS;

/** Item changes made by the worker are guarded by the job lease, so a worker that lost its lease changes nothing. */
public interface GenerationJobItemRepository extends JpaRepository<QuestionGenerationJobItem, Long> {

    String LEASED = " and exists (select 1 from " + JOB + " j where j.id = :jobId and j.workerId = :workerId)";
    String OPEN_STAGES = " and i.stage not in (" + STAGE + ".READY, " + STAGE + ".SAVED, " + STAGE + ".FAILED, " + STAGE + ".CANCELLED)";

    List<QuestionGenerationJobItem> findByJobIdOrderByItemIndexAsc(Long jobId);

    /** How many items of jobs created in [{@code since}, {@code until}) ended saved or failed, by task type and failure code (null when saved). */
    @Query("select j.taskTypeKey, i.stage, i.failureCode, count(i) from " + ITEM + " i, " + JOB
            + " j where j.id = i.jobId and j.createdAt >= :since and j.createdAt < :until and i.stage in (" + STAGE + ".SAVED, " + STAGE
            + ".FAILED) group by j.taskTypeKey, i.stage, i.failureCode")
    List<Object[]> countOutcomesBetween(@Param("since") Instant since, @Param("until") Instant until);

    List<QuestionGenerationJobItem> findByJobIdInOrderByItemIndexAsc(Collection<Long> jobIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = :stage, i.updatedAt = :now where i.jobId = :jobId "
            + "and i.itemIndex = :index" + OPEN_STAGES + LEASED)
    int advance(@Param("jobId") Long jobId, @Param("index") int index, @Param("stage") ItemStage stage,
                @Param("workerId") String workerId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".FAILED, i.failureCode = :code, i.failureNote = :note, "
            + "i.updatedAt = :now where i.jobId = :jobId and i.itemIndex = :index" + OPEN_STAGES + LEASED)
    int fail(@Param("jobId") Long jobId, @Param("index") int index, @Param("code") String code,
             @Param("note") String note, @Param("workerId") String workerId, @Param("now") Instant now);

    /** A question written into the form and not saved: the item is done, with no question in the bank. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".READY, i.failureCode = null, i.failureNote = null, i.checkpoint = null, "
            + "i.updatedAt = :now where i.jobId = :jobId and i.itemIndex = :index" + OPEN_STAGES + LEASED)
    int markReady(@Param("jobId") Long jobId, @Param("index") int index, @Param("workerId") String workerId,
                  @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".SAVED, i.questionPublicId = :questionPublicId, "
            + "i.failureCode = null, i.failureNote = null, i.checkpoint = null, i.updatedAt = :now "
            + "where i.jobId = :jobId and i.itemIndex = :index and i.stage <> " + STAGE + ".SAVED" + LEASED)
    int markSaved(@Param("jobId") Long jobId, @Param("index") int index,
                  @Param("questionPublicId") UUID questionPublicId, @Param("workerId") String workerId,
                  @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".CANCELLED, i.updatedAt = :now "
            + "where i.jobId = :jobId" + OPEN_STAGES + LEASED)
    int cancelOpen(@Param("jobId") Long jobId, @Param("workerId") String workerId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".FAILED, i.failureCode = :code, "
            + "i.updatedAt = :now where i.jobId = :jobId" + OPEN_STAGES + LEASED)
    int failOpen(@Param("jobId") Long jobId, @Param("code") String code, @Param("workerId") String workerId,
                 @Param("now") Instant now);

    /** Keeps what the question has finished, while this worker still holds the job. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.checkpoint = :checkpoint, i.updatedAt = :now where i.jobId = :jobId "
            + "and i.itemIndex = :index" + OPEN_STAGES + LEASED)
    int saveCheckpoint(@Param("jobId") Long jobId, @Param("index") int index, @Param("checkpoint") String checkpoint,
                       @Param("workerId") String workerId, @Param("now") Instant now);

    /**
     * Questions that ended without being saved (cancelled or failed) but still hold a checkpoint: their kept media is
     * removed and the checkpoint cleared by the sweep. Rows are id, requester, checkpoint.
     */
    @Query("select i.id, j.requestedByUserPublicId, i.checkpoint from " + ITEM + " i, " + JOB + " j where j.id = "
            + "i.jobId and i.checkpoint is not null and i.stage in (" + STAGE + ".CANCELLED, " + STAGE + ".FAILED)")
    List<Object[]> findEndedWithCheckpoint(org.springframework.data.domain.Pageable page);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.checkpoint = null where i.id = :id")
    int clearCheckpoint(@Param("id") Long id);

    @Query("select i.checkpoint from " + ITEM + " i where i.jobId = :jobId and i.itemIndex = :index")
    String findCheckpoint(@Param("jobId") Long jobId, @Param("index") int index);

    /** A paused job's unfinished questions wait again (QUEUED); what they finished is kept to go on from. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".QUEUED, i.updatedAt = :now "
            + "where i.jobId = :jobId" + OPEN_STAGES)
    int requeueOpen(@Param("jobId") Long jobId, @Param("now") Instant now);

    /** For a job nobody holds (queued, or whose worker died): no lease to check. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".CANCELLED, i.updatedAt = :now "
            + "where i.jobId = :jobId" + OPEN_STAGES)
    int cancelOpenUnleased(@Param("jobId") Long jobId, @Param("now") Instant now);

    /** Items of the batch children nobody holds (PENDING or QUEUED); call before those children are cancelled. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".CANCELLED, i.updatedAt = :now where i.jobId in "
            + "(select j.id from " + JOB + " j where j.batchId = :batchId and j.status in (" + STATUS + ".PENDING, "
            + STATUS + ".QUEUED))" + OPEN_STAGES)
    int cancelOpenUnleasedByBatch(@Param("batchId") Long batchId, @Param("now") Instant now);

    /** Item count per stage over every child of the batch: the batch progress in one query. */
    @Query("select i.stage, count(i) from " + ITEM + " i where i.jobId in (select j.id from " + JOB
            + " j where j.batchId = :batchId) group by i.stage")
    List<Object[]> countStagesByBatch(@Param("batchId") Long batchId);

    /** Questions saved by any child of the batch (deleted or not): the only ids a bulk draft delete may touch. */
    @Query("select i.questionPublicId from " + ITEM + " i where i.questionPublicId is not null and i.jobId in "
            + "(select j.id from " + JOB + " j where j.batchId = :batchId)")
    List<UUID> findSavedQuestionPublicIdsByBatch(@Param("batchId") Long batchId);

    /** A cancel after the server finished: the saved items whose question was discarded count as cancelled. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update " + ITEM + " i set i.stage = " + STAGE + ".CANCELLED, i.updatedAt = :now "
            + "where i.questionPublicId in :questionIds and i.jobId in (select j.id from " + JOB
            + " j where j.batchId = :batchId)")
    int cancelSavedByQuestions(@Param("batchId") Long batchId, @Param("questionIds") Collection<UUID> questionIds,
                               @Param("now") Instant now);

    /** The saved questions of one job, for a cancel of that job alone. */
    @Query("select i.questionPublicId from " + ITEM + " i where i.jobId = :jobId and i.questionPublicId is not null")
    List<UUID> findSavedQuestionPublicIdsByJob(@Param("jobId") Long jobId);
}
