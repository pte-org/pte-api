package com.pte.reporting.internal.formula.version;

import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.domain.SkillFormulaVersion.Status;
import com.pte.reporting.internal.formula.FormulaConstants;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

/** Reading and writing one version with the errors the API reports; shared by the drafting and approval services. */
@Component
class SkillFormulaVersionStore {

    private final SkillFormulaVersionRepository versions;

    SkillFormulaVersionStore(SkillFormulaVersionRepository versions) {
        this.versions = versions;
    }

    SkillFormulaVersion find(UUID id) {
        return versions.findByPublicId(id).orElseThrow(() ->
                new SkillFormulaException(HttpStatus.NOT_FOUND, FormulaConstants.VERSION_NOT_FOUND));
    }

    /** A version that is about to change: it must exist, still be editable and be in one of the given states. */
    SkillFormulaVersion findChangeable(UUID id, Set<Status> allowed) {
        SkillFormulaVersion version = find(id);
        if (version.isImmutable()) {
            throw new SkillFormulaException(HttpStatus.CONFLICT, FormulaConstants.VERSION_IMMUTABLE);
        }
        if (!allowed.contains(version.getStatus())) {
            throw new SkillFormulaException(HttpStatus.CONFLICT, FormulaConstants.VERSION_STATUS_INVALID);
        }
        return version;
    }

    /** Flushes at once, so a clash with another writer (version number, single ACTIVE) surfaces here as a 409. */
    SkillFormulaVersion save(SkillFormulaVersion version) {
        try {
            return versions.saveAndFlush(version);
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException clash) {
            SkillFormulaException conflict = concurrentChange();
            conflict.initCause(clash);
            throw conflict;
        }
    }

    static void requireLockVersion(SkillFormulaVersion version, Long expected) {
        if (expected == null || expected != version.getLockVersion()) {
            throw concurrentChange();
        }
    }

    static SkillFormulaException concurrentChange() {
        return new SkillFormulaException(HttpStatus.CONFLICT, FormulaConstants.VERSION_CONCURRENT_CHANGE);
    }
}
