package com.pte.session.internal.service.draft;

import com.pte.assessment.ActiveRubricVersionPin;
import com.pte.session.ActiveSkillFormulaPin;
import com.pte.session.domain.ExamSession;
import com.pte.session.internal.exception.draft.ExamRubricNotActiveException;
import com.pte.session.internal.exception.draft.ExamSkillFormulaNotActiveException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * What an exam is scored with, taken when its paper is generated: the ACTIVE rubric version and the ACTIVE skill
 * score formula. Both are read before the paper is built, so a missing one stops generation with nothing created.
 */
@Component
public class ExamScoringPins {

    private final ActiveRubricVersionPin rubrics;
    private final ActiveSkillFormulaPin skillFormulas;

    public ExamScoringPins(ActiveRubricVersionPin rubrics, ActiveSkillFormulaPin skillFormulas) {
        this.rubrics = rubrics;
        this.skillFormulas = skillFormulas;
    }

    public Pins active() {
        UUID rubric = rubrics.activeRubricVersionPublicId().orElseThrow(ExamRubricNotActiveException::new);
        UUID formula = skillFormulas.activeSkillFormulaPublicId().orElseThrow(ExamSkillFormulaNotActiveException::new);
        return new Pins(rubric, formula);
    }

    /** The two versions an exam is pinned to. */
    public record Pins(UUID rubricVersionPublicId, UUID skillFormulaPublicId) {

        public void applyTo(ExamSession session) {
            session.setRubricVersionPublicId(rubricVersionPublicId);
            session.setSkillFormulaPublicId(skillFormulaPublicId);
        }
    }
}
