package com.pte.itembank.internal.generation.prompt.version.dto;

import java.util.UUID;

/**
 * The open proposal of one prompt (DRAFT, PENDING or REJECTED), for the prompt list's status column. A prompt with no
 * open proposal is not listed: it simply runs its version in use.
 */
public record PromptProposalStatus(String category, String key, String status, int versionNo,
                                   UUID authorUserPublicId) {
}
