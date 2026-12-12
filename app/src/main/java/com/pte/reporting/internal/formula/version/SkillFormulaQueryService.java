package com.pte.reporting.internal.formula.version;

import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.domain.SkillFormulaVersion.Status;
import com.pte.reporting.internal.formula.dto.ActiveSkillFormulaResponse;
import com.pte.reporting.internal.formula.dto.SkillFormulaVersionResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Read side of the formula API. */
@Service
public class SkillFormulaQueryService {

    private final SkillFormulaVersionRepository versions;
    private final SkillFormulaVersionStore store;
    private final SkillFormulaResponseMapper mapper;

    public SkillFormulaQueryService(SkillFormulaVersionRepository versions, SkillFormulaVersionStore store,
                                    SkillFormulaResponseMapper mapper) {
        this.versions = versions;
        this.store = store;
        this.mapper = mapper;
    }

    /** Newest first; either filter may be {@code null}. There are few versions, so they are not paged. */
    @Transactional(readOnly = true)
    public List<SkillFormulaVersionResponse> list(Status status, Integer versionNo) {
        return mapper.toResponses(versions.findAllByOrderByVersionNoDesc().stream()
                .filter(version -> status == null || version.getStatus() == status)
                .filter(version -> versionNo == null || version.getVersionNo() == versionNo)
                .toList());
    }

    @Transactional(readOnly = true)
    public SkillFormulaVersionResponse get(UUID id) {
        return mapper.toResponse(store.find(id));
    }

    @Transactional(readOnly = true)
    public ActiveSkillFormulaResponse active() {
        SkillFormulaVersion version = versions.findByStatus(Status.ACTIVE).orElseThrow(SkillFormulaCodec::unavailable);
        return mapper.toActiveResponse(version);
    }
}
