package com.pte.reporting.internal.formula.version;

import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.SecurityRoles;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/** Who may write and who may decide on a formula version; the same people as for rubric versions. */
final class SkillFormulaWorkflowPolicy {

    private SkillFormulaWorkflowPolicy() {
    }

    static void author(CurrentUser caller) {
        caller.requireAnyRole(SecurityRoles.PLATFORM_ADMIN, SecurityRoles.ACADEMIC_MANAGER,
                SecurityRoles.ACADEMIC_STAFF, SecurityRoles.LEGACY_PLATFORM_AUTHOR);
    }

    static void decider(CurrentUser caller) {
        caller.requireAnyRole(SecurityRoles.PLATFORM_ADMIN, SecurityRoles.ACADEMIC_MANAGER);
    }

    /** Below the platform admin, nobody approves their own version; a null author (the seed) is allowed. */
    static void approver(CurrentUser caller, UUID authorUserPublicId) {
        decider(caller);
        if (!caller.hasRole(SecurityRoles.PLATFORM_ADMIN) && caller.userId().equals(authorUserPublicId)) {
            throw new SkillFormulaException(HttpStatus.FORBIDDEN, FormulaConstants.SELF_APPROVAL_FORBIDDEN);
        }
    }
}
