package com.pte.itembank.internal.generation.prompt.version.dto;

/**
 * One reviewer criterion as an editor sees it: a name and the question the reviewer answers. {@code rowId} is opaque:
 * it identifies an existing criterion across saves (null for a new one) and is not the key the reviewer replies with.
 * A built-in criterion can be reworded or removed like any other; {@code builtIn} only marks it as shipped.
 */
public record PromptChecklistRow(String rowId, String name, String question, boolean builtIn) {
}
