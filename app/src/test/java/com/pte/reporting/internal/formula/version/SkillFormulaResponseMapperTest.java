package com.pte.reporting.internal.formula.version;

import com.pte.identity.IdentityService;
import com.pte.identity.domain.User;
import com.pte.reporting.ScoreRounding;
import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.internal.formula.FormulaBlock;
import com.pte.reporting.internal.formula.dto.SkillFormulaVersionResponse;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SkillFormulaResponseMapperTest {

    private final SkillFormulaCodec codec = new SkillFormulaCodec(JsonMapper.builder().build());
    private final IdentityService identity = mock(IdentityService.class);
    private final SkillFormulaResponseMapper mapper = new SkillFormulaResponseMapper(codec, identity);

    @Test
    void namesTheAuthorAndTheApprover() {
        UUID author = user("An Author");
        UUID approver = user("An Approver");
        SkillFormulaVersion version = draftBy(author);
        version.markSubmitted(author, Instant.EPOCH);
        version.markActive(approver, Instant.EPOCH);

        SkillFormulaVersionResponse response = mapper.toResponse(version);

        assertThat(response.authorName()).isEqualTo("An Author");
        assertThat(response.approverName()).isEqualTo("An Approver");
    }

    @Test
    void hasNoApproverNameBeforeADecision() {
        assertThat(mapper.toResponse(draftBy(user("An Author"))).approverName()).isNull();
    }

    private SkillFormulaVersion draftBy(UUID author) {
        List<FormulaBlock> blocks = List.of(FormulaBlock.number("10"));
        String expression = codec.compile(blocks, ScoreRounding.HALF_UP).expression();
        return SkillFormulaVersion.draft(2, "Scale", codec.encode(blocks), expression, ScoreRounding.HALF_UP, author);
    }

    private UUID user(String name) {
        UUID id = UUID.randomUUID();
        User user = mock(User.class);
        when(user.getFullName()).thenReturn(name);
        when(identity.findById(id)).thenReturn(Optional.of(user));
        return id;
    }
}
