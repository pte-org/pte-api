package com.pte.attempt.internal.dto.response;

/**
 * The sample answer of one exam item, encoded exactly as a submitted answer payload of its task type.
 * {@code payload} is null when the item has no sample answer (speaking tasks, or a missing reference).
 */
public record DemoAnswerResponse(String payload) {
}
