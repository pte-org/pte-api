package com.pte.itembank.internal.generation.batch;

import com.pte.itembank.internal.generation.batch.dto.BatchCancelRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteRequest;
import com.pte.itembank.internal.generation.batch.dto.BatchDraftDeleteResponse;
import com.pte.itembank.internal.generation.batch.dto.GenerationBatchResponse;
import com.pte.itembank.internal.generation.constant.BatchGenerationConstants;
import com.pte.itembank.internal.generation.domain.BatchStatus;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * The cancel of the batch page. The server is often done before the page has replayed it, so the page sends the
 * saved questions it had not shown yet: the batch is cancelled if it still runs, those questions are deleted, and the
 * batch closes as cancelled even when the server had already finished it.
 */
@Service
public class BatchCancelService {

    private final QuestionGenerationBatchService batchService;
    private final QuestionGenerationBatchQueryService queries;
    private final BatchDraftDeletionService drafts;

    public BatchCancelService(QuestionGenerationBatchService batchService,
                              QuestionGenerationBatchQueryService queries, BatchDraftDeletionService drafts) {
        this.batchService = batchService;
        this.queries = queries;
        this.drafts = drafts;
    }

    public GenerationBatchResponse cancel(UUID publicId, BatchCancelRequest request, CurrentUser caller) {
        BatchStatus status = queries.require(publicId, caller).getStatus();
        if (BatchStatus.OPEN.contains(status)) {
            batchService.cancel(publicId, caller);
        }
        Long batchId = queries.require(publicId, caller).getId();
        batchService.closeAsSeen(batchId, deleted(publicId, request.idsOrEmpty(), caller));
        return queries.detail(batchId);
    }

    /** Only the questions really deleted count as cancelled; one the rules refuse (not a draft) stays as it is. */
    private List<UUID> deleted(UUID publicId, List<UUID> ids, CurrentUser caller) {
        if (ids.isEmpty()) {
            return List.of();
        }
        BatchDraftDeleteResponse response = drafts.deleteDrafts(publicId, new BatchDraftDeleteRequest(ids), caller);
        return response.items().stream()
                .filter(item -> BatchGenerationConstants.RESULT_DELETED.equals(item.result()))
                .map(BatchDraftDeleteResponse.Item::questionPublicId)
                .toList();
    }
}
