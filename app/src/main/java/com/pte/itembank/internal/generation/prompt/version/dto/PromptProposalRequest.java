package com.pte.itembank.internal.generation.prompt.version.dto;

import com.pte.itembank.internal.generation.prompt.PromptContent;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * The content someone proposes for a prompt. It starts the prompt's proposal when none is open, or replaces the
 * content of the open one; then {@code expectedLockVersion} is the one the editor loaded, so a lost update is refused.
 */
public record PromptProposalRequest(@NotNull PromptContent content, Long expectedLockVersion, Integer baseVersionNo,
                                    List<PromptChecklistRow> checklist) {

    /** Without checklist rows: the reviewer checklist, if sent, travels inside {@code content}. */
    public PromptProposalRequest(PromptContent content, Long expectedLockVersion, Integer baseVersionNo) {
        this(content, expectedLockVersion, baseVersionNo, null);
    }

    /**
     * {@code baseVersionNo} is the number of the version in use the editor loaded; a save that starts a proposal is
     * refused when another version has been applied since.
     */
    public PromptProposalRequest(PromptContent content, Long expectedLockVersion) {
        this(content, expectedLockVersion, null);
    }
}
