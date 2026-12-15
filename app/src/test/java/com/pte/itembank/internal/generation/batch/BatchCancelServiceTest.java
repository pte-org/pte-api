package com.pte.itembank.internal.generation.batch;

import com.pte.itembank.internal.generation.batch.dto.BatchCancelRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteResponse;
import com.pte.itembank.internal.generation.domain.BatchStatus;
import com.pte.itembank.internal.generation.domain.QuestionGenerationBatch;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BatchCancelServiceTest {

    private final QuestionGenerationBatchService batchService = mock(QuestionGenerationBatchService.class);
    private final QuestionGenerationBatchQueryService queries = mock(QuestionGenerationBatchQueryService.class);
    private final BatchDraftDeletionService drafts = mock(BatchDraftDeletionService.class);
    private final BatchCancelService service = new BatchCancelService(batchService, queries, drafts);
    private final CurrentUser caller = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_STAFF"));
    private final UUID publicId = UUID.randomUUID();

    private void batchIs(BatchStatus status) {
        QuestionGenerationBatch batch = new QuestionGenerationBatch();
        batch.setId(7L);
        batch.setStatus(status);
        when(queries.require(publicId, caller)).thenReturn(batch);
    }

    @Test
    void aRunningBatchIsCancelledThenTheUnshownQuestionsAreDiscarded() {
        batchIs(BatchStatus.RUNNING);
        UUID shownLater = UUID.randomUUID();
        when(drafts.deleteDrafts(eq(publicId), any(BatchDraftDeleteRequest.class), eq(caller)))
                .thenReturn(new BatchDraftDeleteResponse(1, 1, 0,
                        List.of(new BatchDraftDeleteResponse.Item(shownLater, "deleted", null))));

        service.cancel(publicId, new BatchCancelRequest(List.of(shownLater)), caller);

        verify(batchService).cancel(publicId, caller);
        verify(batchService).closeAsSeen(7L, List.of(shownLater));
    }

    @Test
    void aFinishedBatchIsNotCancelledAgainButClosesAsSeen() {
        batchIs(BatchStatus.COMPLETED);

        service.cancel(publicId, new BatchCancelRequest(List.of()), caller);

        verify(batchService, never()).cancel(any(), any());
        verify(drafts, never()).deleteDrafts(any(), any(), any());
        verify(batchService).closeAsSeen(7L, List.of());
    }

    @Test
    void aQuestionTheRulesRefuseToDeleteIsNotCountedAsCancelled() {
        batchIs(BatchStatus.COMPLETED);
        UUID approved = UUID.randomUUID();
        when(drafts.deleteDrafts(eq(publicId), any(BatchDraftDeleteRequest.class), eq(caller)))
                .thenReturn(new BatchDraftDeleteResponse(1, 0, 0,
                        List.of(new BatchDraftDeleteResponse.Item(approved, "skipped_not_draft", "X"))));

        service.cancel(publicId, new BatchCancelRequest(List.of(approved)), caller);

        verify(batchService).closeAsSeen(eq(7L), eq(List.of()));
    }
}
