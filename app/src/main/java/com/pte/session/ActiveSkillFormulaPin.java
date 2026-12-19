package com.pte.session;

import java.util.Optional;
import java.util.UUID;

/**
 * The skill score formula an exam is pinned to when its paper is generated. Reporting owns the formulas and
 * implements this; the session module never imports reporting.
 */
public interface ActiveSkillFormulaPin {

    /** The public id of the ACTIVE skill score formula version, or empty when none is active. */
    Optional<UUID> activeSkillFormulaPublicId();
}
