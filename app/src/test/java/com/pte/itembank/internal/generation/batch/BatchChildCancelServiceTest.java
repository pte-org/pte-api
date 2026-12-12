package com.pte.itembank.internal.generation.batch;

import com.pte.itembank.internal.generation.batch.dto.BatchCancelRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BatchChildCancelServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
    private static final long BATCH_ID = 7L;
    private static final long JOB_ID = 70L;

    private final QuestionGenerationBatchQueryService queries = mock(QuestionGenerationBatchQueryService.class);
    private final GenerationJobRepository jobs = mock(GenerationJobRepository.class);
    private final GenerationJobItemRepository items = mock(GenerationJobItemRepository.class);
    private final GenerationBatchRepository batches = mock(GenerationBatchRepository.class);
    private final BatchChainingService chaining = mock(BatchChainingService.class);
    private final BatchDraftDeletionService drafts = mock(BatchDraftDeletionService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final BatchChildCancelService service = new BatchChildCancelService(queries, jobs, items, batches, chaining,
            drafts, events, mock(AuditLogService.class), transactions, Clock.fixed(NOW, ZoneOffset.UTC));
    private final CurrentUser caller = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_STAFF"));
    private final UUID batchPublicId = UUID.randomUUID();
    private final UUID jobPublicId = UUID.randomUUID();
    private final QuestionGenerationBatch batch = new QuestionGenerationBatch();
    private final QuestionGenerationJob job = new QuestionGenerationJob();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        doAnswer(call -> {
            ((Consumer<TransactionStatus>) call.getArgument(0)).accept(null);
            return null;
        }).when(transactions).executeWithoutResult(any());
        batch.setId(BATCH_ID);
        batch.setStatus(BatchStatus.RUNNING);
        job.setId(JOB_ID);
        job.setPublicId(jobPublicId);
        job.setBatchId(BATCH_ID);
        when(queries.require(batchPublicId, caller)).thenReturn(batch);
        when(jobs.findByPublicIdAndDeletedFalse(jobPublicId)).thenReturn(Optional.of(job));
        when(batches.findByIdForUpdate(BATCH_ID)).thenReturn(Optional.of(batch));
        when(batches.findById(BATCH_ID)).thenReturn(Optional.of(batch));
    }

    @Test
    void aWaitingQuestionEndsNowAndTheBatchMovesOn() {
        when(jobs.cancelQueued(eq(jobPublicId), any())).thenReturn(1);

        service.cancel(batchPublicId, jobPublicId, new BatchCancelRequest(null), caller);

        verify(items).cancelOpenUnleased(JOB_ID, NOW);
        verify(chaining).onChildTerminal(BATCH_ID, JOB_ID);
        verify(events, never()).publishEvent(any());
    }

    @Test
    void aRunningQuestionIsAskedToStop() {
        when(jobs.cancelQueued(eq(jobPublicId), any())).thenReturn(0);
        when(jobs.markCancelling(jobPublicId)).thenReturn(1);

        service.cancel(batchPublicId, jobPublicId, new BatchCancelRequest(null), caller);

        verify(events).publishEvent(new GenerationCancelRequested(jobPublicId));
        verify(chaining, never()).onChildTerminal(anyLong(), anyLong());
    }

    @Test
    void onlyTheUnshownQuestionsOfThisJobAreDiscardedAndAClosedBatchIsRecounted() {
        batch.setStatus(BatchStatus.COMPLETED);
        batch.setTotalRequested(3);
        batch.setSucceededCount(2);
        UUID mine = UUID.randomUUID();
        UUID another = UUID.randomUUID();
        when(items.findSavedQuestionPublicIdsByJob(JOB_ID)).thenReturn(List.of(mine));
        when(drafts.deleteDrafts(eq(batchPublicId), any(BatchDraftDeleteRequest.class), eq(caller)))
                .thenReturn(new BatchDraftDeleteResponse(1, 1, 0,
                        List.of(new BatchDraftDeleteResponse.Item(mine, "deleted", null))));

        service.cancel(batchPublicId, jobPublicId, new BatchCancelRequest(List.of(mine, another)), caller);

        verify(drafts).deleteDrafts(batchPublicId, new BatchDraftDeleteRequest(List.of(mine)), caller);
        verify(items).cancelSavedByQuestions(BATCH_ID, List.of(mine), NOW);
        verify(jobs).cancelFinishedWithCancelledItems(BATCH_ID);
        verify(batches).restatusClosed(BATCH_ID, BatchStatus.PARTIALLY_COMPLETED, NOW);
    }

    @Test
    void aJobOfAnotherBatchIsNotFound() {
        job.setBatchId(99L);

        assertThatThrownBy(() -> service.cancel(batchPublicId, jobPublicId, new BatchCancelRequest(null), caller))
                .isInstanceOf(GenerationJobNotFoundException.class);
    }
}
