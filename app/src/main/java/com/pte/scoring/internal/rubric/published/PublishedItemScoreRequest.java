package com.pte.scoring.internal.rubric.published;

import com.pte.scoring.internal.constant.RubricConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/** Sample answers to be scored with the ACTIVE rubric; nothing here comes from a real attempt. */
public record PublishedItemScoreRequest(
        @NotEmpty @Size(max = RubricConstants.MAX_PUBLISHED_ITEMS) List<@NotNull @Valid Item> items) {

    /** {@code wordCount} is the maximum of a trait scored per word; null for the other task types. */
    public record Item(@NotBlank @Size(max = RubricConstants.MAX_TASK_TYPE_LENGTH) String taskType,
                       @NotNull @Size(max = RubricConstants.MAX_TRAIT_SCORE_ENTRIES) Map<String, Integer> traitScores,
                       Integer wordCount) {
    }
}
