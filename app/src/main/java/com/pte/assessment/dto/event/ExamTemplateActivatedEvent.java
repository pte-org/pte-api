package com.pte.assessment.dto.event;

import java.time.Instant;
import java.util.UUID;

/** A platform template version became the default every centre builds its exams from. */
public record ExamTemplateActivatedEvent(UUID templatePublicId, String name, int version, Instant occurredAt) {
}
