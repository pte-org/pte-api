package com.pte.reporting.domain;

import com.pte.shared.domain.BaseEntity;
import com.pte.shared.formula.ScoreRounding;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * One platform-wide version of the skill score formula. Lifecycle: DRAFT -> PENDING -> ACTIVE (approval activates) |
 * REJECTED; the old ACTIVE becomes RETIRED. ACTIVE and RETIRED rows are immutable: the service refuses changes and
 * the V80 trigger rejects any UPDATE other than ACTIVE -> RETIRED. Transition rules live in the service.
 */
@Entity
@Table(name = "skill_score_formulas")
@Getter
@org.hibernate.annotations.SQLRestriction("deleted = false")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SkillFormulaVersion extends BaseEntity {

    public enum Status {
        DRAFT, PENDING, ACTIVE, REJECTED, RETIRED
    }

    @Column(name = "version_no", nullable = false, updatable = false)
    private int versionNo;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "blocks", nullable = false)
    private String blocks;

    @Column(name = "expression", nullable = false, length = 4000)
    private String expression;

    @Enumerated(EnumType.STRING)
    @Column(name = "rounding", nullable = false, length = 16)
    private ScoreRounding rounding;

    @Column(name = "author_user_public_id", updatable = false)
    private UUID authorUserPublicId;

    @Column(name = "updated_by_user_public_id")
    private UUID updatedByUserPublicId;

    @Column(name = "approver_user_public_id")
    private UUID approverUserPublicId;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "retired_at")
    private Instant retiredAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    public static SkillFormulaVersion draft(int versionNo, String name, String blocksJson, String expression,
                                            ScoreRounding rounding, UUID authorUserPublicId) {
        SkillFormulaVersion version = new SkillFormulaVersion();
        version.versionNo = versionNo;
        version.name = name;
        version.blocks = blocksJson;
        version.expression = expression;
        version.rounding = rounding;
        version.authorUserPublicId = authorUserPublicId;
        version.updatedByUserPublicId = authorUserPublicId;
        version.status = Status.DRAFT;
        return version;
    }

    /** A rejected version goes back to DRAFT once it is edited. */
    public void revise(String newName, String blocksJson, String newExpression, ScoreRounding newRounding,
                       UUID editorPublicId) {
        name = newName;
        blocks = blocksJson;
        expression = newExpression;
        rounding = newRounding;
        updatedByUserPublicId = editorPublicId;
        status = Status.DRAFT;
        approverUserPublicId = null;
        submittedAt = null;
        decidedAt = null;
    }

    public void markSubmitted(UUID submitterPublicId, Instant now) {
        status = Status.PENDING;
        updatedByUserPublicId = submitterPublicId;
        submittedAt = now;
    }

    public void markActive(UUID approverPublicId, Instant now) {
        status = Status.ACTIVE;
        approverUserPublicId = approverPublicId;
        updatedByUserPublicId = approverPublicId;
        decidedAt = now;
        activatedAt = now;
    }

    public void markRejected(UUID approverPublicId, Instant now) {
        status = Status.REJECTED;
        approverUserPublicId = approverPublicId;
        updatedByUserPublicId = approverPublicId;
        decidedAt = now;
    }

    public boolean isImmutable() {
        return status == Status.ACTIVE || status == Status.RETIRED;
    }
}
