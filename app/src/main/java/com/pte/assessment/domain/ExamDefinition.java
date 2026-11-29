package com.pte.assessment.domain;

import com.pte.assessment.domain.enums.ExamDefinitionStatus;
import com.pte.assessment.domain.enums.TemplatePolicy;
import com.pte.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A versioned PTE scoring scheme (e.g. "PTE_Score_Template"): which task types exist,
 * how many questions of each, their timing, how they are scored, and their
 * weight toward each skill/Overall. {@code ExamSnapshot} pins one by
 * {@code publicId} at publish time (assessment module, Phase 2) so a
 * published exam's scoring never drifts when a later template is activated.
 *
 * <p>Lifecycle: DRAFT (freely editable) -> ACTIVE (exactly one at a time,
 * see {@code ScoreTemplateAdminService#activate}) -> RETIRED. ACTIVE/RETIRED
 * are immutable once reached — enforced in the service layer, mirroring
 * {@code ExamSnapshot}'s own write-once convention, not a DB trigger.
 *
 * <p>Approval mark: {@code approvedAt}/{@code approvedBy} track when an ACADEMIC_MANAGER
 * approves a template, enabling conditional activation (phase 02). The mark is cleared
 * when the template is edited.
 */
@Entity
@Table(name = "exam_definitions", indexes = {
        @Index(name = "idx_exam_definitions_code", columnList = "code")
})
@Getter
@Setter
@NoArgsConstructor
public class ExamDefinition extends BaseEntity {

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private int version;

    @Column(nullable = false)
    private String name;

    /** Platform academic author; null is retained for legacy templates. */
    @Column(name = "author_user_public_id")
    private java.util.UUID authorUserPublicId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExamDefinitionStatus status = ExamDefinitionStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_policy", nullable = false, length = 16)
    private TemplatePolicy templatePolicy = TemplatePolicy.STANDARD_PTE;

    /** Owning host tenant; null = platform default template managed by admins. */
    @Column(name = "tenant_id")
    private java.util.UUID tenantId;

    /** Default template a host template was cloned from; bounds the task types the host may keep. */
    @Column(name = "base_definition_public_id")
    private java.util.UUID baseDefinitionPublicId;

    /** Rubric version pinned when this template was created or cloned; nullable for legacy templates. */
    @Column(name = "rubric_version_public_id")
    private java.util.UUID rubricVersionPublicId;

    /** Pearson time window; null when the template carries no time limits. */
    @Embedded
    private ExamTimeFrame timeFrame;

    /** Time of the whole Reading part in seconds, shared by its items; null when not set. */
    @Column(name = "reading_seconds")
    private Integer readingSeconds;

    /** Time of the whole Listening part in seconds, Summarize Spoken Text included; null when not set. */
    @Column(name = "listening_seconds")
    private Integer listeningSeconds;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    /** Guards draft edits: two overlapping item replacements fail instead of duplicating rows. */
    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    /** CEFR mix exams built from this template aim for; empty means questions are drawn without regard to level. */
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "exam_definition_cefr_targets", joinColumns = @JoinColumn(name = "exam_definition_id"))
    private List<ExamCefrTarget> cefrTargets = new ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "exam_definition_items", joinColumns = @JoinColumn(name = "exam_definition_id"))
    @OrderBy("sequence ASC")
    private List<ExamDefinitionItem> items = new ArrayList<>();

    /** When this template was approved by an ACADEMIC_MANAGER (phase 02, FR-05). Null for unapproved drafts. */
    @Column(name = "approved_at")
    private Instant approvedAt;

    /** Who approved this template. Null for legacy templates or those approved before system change. */
    @Column(name = "approved_by")
    private UUID approvedBy;

    public void addItem(ExamDefinitionItem item) {
        items.add(item);
    }

    public boolean isHostOwned() {
        return tenantId != null;
    }
}
