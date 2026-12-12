package com.pte.itembank.internal.generation.batch.dto;

import com.pte.itembank.internal.generation.constant.BatchGenerationConstants;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * {@code POST /batches/{id}/cancel} body, sent by the batch page: the saved questions its replay had not shown yet.
 * They are deleted with the cancel, so the batch ends as the person saw it, even when the server had finished it.
 */
public record BatchCancelRequest(
        // Every question of the biggest batch may still be unshown.
        @Size(max = BatchGenerationConstants.MAX_ITEMS_PER_BATCH_HARD_LIMIT,
                message = BatchGenerationConstants.MAX_DISCARD_MESSAGE)
        List<@NotNull UUID> discardQuestionIds) {

    public List<UUID> idsOrEmpty() {
        return discardQuestionIds == null ? List.of() : discardQuestionIds;
    }
}
