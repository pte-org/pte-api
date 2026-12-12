package com.pte.itembank.internal.generation.batch;

import com.pte.itembank.internal.generation.batch.dto.BatchCancelRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteResponse;
import com.pte.itembank.internal.generation.batch.dto.GenerationBatchResponse;
import com.pte.itembank.internal.generation.constant.BatchGenerationConstants;
import com.pte.itembank.internal.generation.domain.BatchStatus;
import com.pte.itembank.internal.generation.domain.QuestionGenerationBatch;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJob;
import com.pte.itembank.internal.generation.exception.GenerationJobNotFoundException;
import com.pte.itembank.internal.generation.repository.GenerationBatchRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import com.pte.itembank.internal.generation.worker.GenerationCancelRequested;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Cancels one child of a batch from the batch page; the rest of the batch goes on. A waiting child is cancelled at
 * once and its lane goes to the next one, a running one is asked to stop. The questions it saved that the page had not
 * shown yet are deleted, so the child ends as the person saw it, even when the server had already finished it.
 */
@Service
public class BatchChildCancelService {

    private final QuestionGenerationBatchQueryService queries;
    private final GenerationJobRepository jobs;
    private final GenerationJobItemRepository items;
    private final GenerationBatchRepository batches;
    private final BatchChainingService chaining;
    private final BatchDraftDeletionService drafts;
    private final ApplicationEventPublisher events;
    private final AuditLogService audit;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public BatchChildCancelService(QuestionGenerationBatchQueryService queries, GenerationJobRepository jobs,
                                   GenerationJobItemRepository items, GenerationBatchRepository batches,
                                   BatchChainingService chaining, BatchDraftDeletionService drafts,
                                   ApplicationEventPublisher events, AuditLogService audit,
                                   TransactionTemplate transactions, Clock clock) {
        this.queries = queries;
        this.jobs = jobs;
        this.items = items;
        this.batches = batches;
        this.chaining = chaining;
        this.drafts = drafts;
        this.events = events;
        this.audit = audit;
        this.transactions = transactions;
        this.clock = clock;
    }

    public GenerationBatchResponse cancel(UUID batchPublicId, UUID jobPublicId, BatchCancelRequest request,
                                          CurrentUser caller) {
        long batchId = queries.require(batchPublicId, caller).getId();
        QuestionGenerationJob job = jobs.findByPublicIdAndDeletedFalse(jobPublicId)
                .filter(child -> child.getBatchId() != null && child.getBatchId() == batchId)
                .orElseThrow(GenerationJobNotFoundException::new);
        transactions.executeWithoutResult(status -> stop(batchId, job));
        List<UUID> deleted = deleted(batchPublicId, ofJob(job, request.idsOrEmpty()), caller);
        transactions.executeWithoutResult(status -> closeAsSeen(batchId, job, deleted));
        audit.record(caller, BatchGenerationConstants.BATCH_AGGREGATE, batchPublicId.toString(),
                BatchGenerationConstants.BATCH_CHILD_CANCELLED,
                String.format(BatchGenerationConstants.BATCH_CHILD_CANCELLED_SUMMARY, jobPublicId, deleted.size()));
        return queries.detail(batchId);
    }

    /** A waiting child (held at a step included) ends now and lets the batch move on; a running one is asked to stop. */
    private void stop(long batchId, QuestionGenerationJob job) {
        batches.findByIdForUpdate(batchId);
        Instant now = clock.instant();
        if (jobs.cancelQueued(job.getPublicId(), now) > 0) {
            items.cancelOpenUnleased(job.getId(), now);
            jobs.refreshCounters(job.getId());
            chaining.onChildTerminal(batchId, job.getId());
        } else if (jobs.markCancelling(job.getPublicId()) == 1) {
            events.publishEvent(new GenerationCancelRequested(job.getPublicId()));
        }
    }

    /** Only questions of this child are touched, whatever the page sent. */
    private List<UUID> ofJob(QuestionGenerationJob job, List<UUID> ids) {
        Set<UUID> saved = new HashSet<>(items.findSavedQuestionPublicIdsByJob(job.getId()));
        return ids.stream().filter(saved::contains).toList();
    }

    /** Only the questions really deleted count as cancelled; one the rules refuse (not a draft) stays as it is. */
    private List<UUID> deleted(UUID batchPublicId, List<UUID> ids, CurrentUser caller) {
        if (ids.isEmpty()) {
            return List.of();
        }
        BatchDraftDeleteResponse response = drafts.deleteDrafts(batchPublicId, new BatchDraftDeleteRequest(ids), caller);
        return response.items().stream()
                .filter(item -> BatchGenerationConstants.RESULT_DELETED.equals(item.result()))
                .map(BatchDraftDeleteResponse.Item::questionPublicId)
                .toList();
    }

    /**
     * The discarded questions count as cancelled and a finished child holding one reads as cancelled. A batch the
     * server had already closed takes its final status again from the new counters.
     */
    private void closeAsSeen(long batchId, QuestionGenerationJob job, List<UUID> deleted) {
        QuestionGenerationBatch batch = batches.findByIdForUpdate(batchId).orElseThrow();
        Instant now = clock.instant();
        if (!deleted.isEmpty()) {
            items.cancelSavedByQuestions(batchId, deleted, now);
            jobs.cancelFinishedWithCancelledItems(batchId);
            jobs.refreshCounters(job.getId());
        }
        batches.refreshCounters(batchId, now);
        if (!BatchStatus.OPEN.contains(batch.getStatus())) {
            QuestionGenerationBatch counted = batches.findById(batchId).orElseThrow();
            batches.restatusClosed(batchId, BatchStatusCalculator.of(false, counted.getSucceededCount(),
                    counted.getTotalRequested()), now);
        }
    }
}
