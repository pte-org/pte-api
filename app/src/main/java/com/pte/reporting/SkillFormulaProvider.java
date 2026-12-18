package com.pte.reporting;

import java.util.UUID;

/** The formula in force, for every module that scores a skill. */
public interface SkillFormulaProvider {

    /** The ACTIVE version. Fails rather than falling back to a built-in formula when there is none. */
    SkillFormula active();

    /** The public id of the ACTIVE version, for a caller that pins the formula it scored with. */
    UUID activeVersionPublicId();

    /** One saved version whatever its status, so a pinned score keeps the formula it was given. */
    SkillFormula version(UUID versionPublicId);
}
