package com.pte.reporting.internal.formula.version;

import com.pte.identity.IdentityService;
import com.pte.identity.domain.User;
import com.pte.reporting.ScoreRange;
import com.pte.reporting.SkillFormula;
import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.internal.formula.dto.ActiveSkillFormulaResponse;
import com.pte.reporting.internal.formula.dto.SkillFormulaVersionResponse;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Versions as the API returns them, with the general score scale and the names of who wrote and approved them. */
@Component
public class SkillFormulaResponseMapper {

    private final SkillFormulaCodec codec;
    private final IdentityService identity;

    public SkillFormulaResponseMapper(SkillFormulaCodec codec, IdentityService identity) {
        this.codec = codec;
        this.identity = identity;
    }

    public SkillFormulaVersionResponse toResponse(SkillFormulaVersion version) {
        return toResponse(version, new HashMap<>());
    }

    /** As above for a list, asking for each user's name only once. */
    List<SkillFormulaVersionResponse> toResponses(List<SkillFormulaVersion> versions) {
        Map<UUID, String> names = new HashMap<>();
        return versions.stream().map(version -> toResponse(version, names)).toList();
    }

    ActiveSkillFormulaResponse toActiveResponse(SkillFormulaVersion version) {
        SkillFormula formula = codec.compileStored(version.getBlocks(), version.getRounding());
        ScoreRange scale = nominalScale(formula);
        return new ActiveSkillFormulaResponse(version.getVersionNo(), codec.decode(version.getBlocks()),
                version.getExpression(), version.getRounding(), min(scale), max(scale));
    }

    /** The scale of one task type carrying all the weight, for places with no exam template. */
    static ScoreRange nominalScale(SkillFormula formula) {
        return formula.displayRange(List.of(List.of(FormulaConstants.NOMINAL_WEIGHT))).orElse(null);
    }

    static Integer min(ScoreRange scale) {
        return scale == null ? null : scale.min();
    }

    static Integer max(ScoreRange scale) {
        return scale == null ? null : scale.max();
    }

    private SkillFormulaVersionResponse toResponse(SkillFormulaVersion version, Map<UUID, String> names) {
        ScoreRange scale = nominalScale(codec.compileStored(version.getBlocks(), version.getRounding()));
        return new SkillFormulaVersionResponse(version.getPublicId(), version.getVersionNo(),
                version.getName(), version.getStatus().name(), codec.decode(version.getBlocks()), version.getExpression(),
                version.getRounding(), min(scale), max(scale), version.getLockVersion(),
                version.getAuthorUserPublicId(), nameOf(version.getAuthorUserPublicId(), names),
                version.getUpdatedByUserPublicId(), nameOf(version.getUpdatedByUserPublicId(), names),
                version.getApproverUserPublicId(), nameOf(version.getApproverUserPublicId(), names),
                version.getSubmittedAt(), version.getDecidedAt(), version.getActivatedAt(), version.getRetiredAt(), version.getCreatedAt(),
                version.getUpdatedAt());
    }

    private String nameOf(UUID userPublicId, Map<UUID, String> names) {
        if (userPublicId == null) {
            return null;
        }
        return names.computeIfAbsent(userPublicId,
                id -> identity.findById(id).map(User::getFullName).orElse(null));
    }
}
