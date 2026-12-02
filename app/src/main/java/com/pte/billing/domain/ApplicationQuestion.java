package com.pte.billing.domain;

import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A screening question on the public organization application, written in both languages. Platform admins edit
 * these freely: an application stores a snapshot of what it answered, so changing a question here never alters an
 * application that was already submitted.
 */
@Entity
@Table(name = "application_questions")
@Getter
@Setter
@NoArgsConstructor
public class ApplicationQuestion extends BaseEntity {

    @Column(name = "prompt_vi", nullable = false, length = 500)
    private String promptVi;

    @Column(name = "prompt_en", nullable = false, length = 500)
    private String promptEn;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false, length = 16)
    private ApplicationQuestionType questionType = ApplicationQuestionType.TEXT;

    /** Lower bound for a {@code NUMBER} answer; null means unbounded. */
    @Column(name = "min_value")
    private Integer minValue;

    /** Upper bound for a {@code NUMBER} answer; null means unbounded. */
    @Column(name = "max_value")
    private Integer maxValue;

    /** For a {@code SINGLE_CHOICE} question: JSON {@code [{value, labelVi, labelEn}]}; null for every other kind. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "options")
    private String options;

    @Column(nullable = false)
    private boolean required;

    /** Only active questions are shown on the application form. */
    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
