package com.pte.scoring.domain;

import com.pte.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * The stored scoring prompt version one exam session is scored with for one prompt key (a task type): the version
 * in use when the session's first answer of that key was scored. Every later answer of the session, a retry included,
 * is sent the same version, so a prompt activated mid-scoring never splits one session between two prompts. Rows
 * are written by {@code ScoringPromptPinRepository#insertIfAbsent} only and never change.
 */
@Entity
@Table(name = "exam_session_prompt_pins")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamSessionPromptPin extends BaseEntity {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "session_public_id", nullable = false, updatable = false)
    private UUID sessionPublicId;

    @Column(name = "prompt_key", nullable = false, updatable = false, length = 64)
    private String promptKey;

    @Column(name = "prompt_version_public_id", nullable = false, updatable = false)
    private UUID promptVersionPublicId;
}
