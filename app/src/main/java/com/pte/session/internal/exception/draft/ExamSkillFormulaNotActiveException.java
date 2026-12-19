package com.pte.session.internal.exception.draft;

import com.pte.session.internal.constant.SessionConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** An exam cannot be generated: its paper pins the active skill score formula and none is active. */
public class ExamSkillFormulaNotActiveException extends DomainException {

    public ExamSkillFormulaNotActiveException() {
        super(HttpStatus.CONFLICT, SessionConstants.EXAM_SKILL_FORMULA_NOT_ACTIVE, null,
                SessionConstants.EXAM_SKILL_FORMULA_NOT_ACTIVE_FRIENDLY);
    }
}
