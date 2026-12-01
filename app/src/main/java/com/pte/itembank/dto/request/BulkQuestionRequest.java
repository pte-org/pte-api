package com.pte.itembank.dto.request;

import com.pte.itembank.internal.constant.ItembankConstants;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Body of a bulk step ({@code POST /questions/submit-approval}, {@code POST /questions/approve}): the questions to
 * move, or {@code all} for every question waiting at that step. "All" is asked for in so many words, so an empty list
 * can never move every question by mistake.
 */
public record BulkQuestionRequest(@Size(max = ItembankConstants.BULK_STATUS_MAX) List<UUID> publicIds, boolean all) {
}
