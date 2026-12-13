package com.pte.reporting.internal.formula.version;

import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** A formula version that cannot be read, saved or moved to the requested status; codes live in FormulaConstants. */
public class SkillFormulaException extends DomainException {

    public SkillFormulaException(HttpStatus status, String code) {
        super(status, code);
    }

    /** As above, with details for the caller, such as which blocks are wrong. */
    public SkillFormulaException(HttpStatus status, String code, Object data) {
        super(status, code, data);
    }
}
