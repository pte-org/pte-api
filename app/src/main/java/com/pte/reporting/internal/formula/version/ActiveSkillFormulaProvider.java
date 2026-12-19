package com.pte.reporting.internal.formula.version;

import com.pte.reporting.SkillFormula;
import com.pte.reporting.SkillFormulaProvider;
import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.domain.SkillFormulaVersion.Status;
import com.pte.session.ActiveSkillFormulaPin;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import java.util.UUID;

/** Reads the ACTIVE row on every call, so an activation takes effect at once. */
@Service
public class ActiveSkillFormulaProvider implements SkillFormulaProvider, ActiveSkillFormulaPin {

    private final SkillFormulaVersionRepository versions;
    private final SkillFormulaCodec codec;

    public ActiveSkillFormulaProvider(SkillFormulaVersionRepository versions, SkillFormulaCodec codec) {
        this.versions = versions;
        this.codec = codec;
    }

    @Override
    @Transactional(readOnly = true)
    public SkillFormula active() {
        return applied().formula();
    }

    @Override
    @Transactional(readOnly = true)
    public UUID activeVersionPublicId() {
        return versions.findByStatus(Status.ACTIVE).orElseThrow(SkillFormulaCodec::unavailable).getPublicId();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> activeSkillFormulaPublicId() {
        return versions.findByStatus(Status.ACTIVE).map(SkillFormulaVersion::getPublicId);
    }

    @Override
    @Transactional(readOnly = true)
    public SkillFormula version(UUID versionPublicId) {
        return applied(versionPublicId).formula();
    }

    /** As {@link #active}, for a report that records which formula scored it. */
    @Transactional(readOnly = true)
    public AppliedFormula applied() {
        return compiled(versions.findByStatus(Status.ACTIVE).orElseThrow(SkillFormulaCodec::unavailable));
    }

    /** One saved version whatever its status, so the simulator can try a formula before it is activated. */
    @Transactional(readOnly = true)
    public AppliedFormula applied(UUID versionPublicId) {
        return compiled(versions.findByPublicId(versionPublicId).orElseThrow(() ->
                new SkillFormulaException(HttpStatus.NOT_FOUND, FormulaConstants.VERSION_NOT_FOUND)));
    }

    private AppliedFormula compiled(SkillFormulaVersion version) {
        SkillFormula formula = codec.compileStored(version.getBlocks(), version.getRounding());
        return new AppliedFormula(version.getVersionNo(), codec.decode(version.getBlocks()), formula);
    }
}
