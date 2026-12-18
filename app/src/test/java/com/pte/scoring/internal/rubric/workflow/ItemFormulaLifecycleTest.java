package com.pte.scoring.internal.rubric.workflow;

import com.pte.assessment.ExamDefinitionService;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.rubric.dto.RubricSimulationRequest;
import com.pte.scoring.internal.rubric.formula.ItemFormulaJson;
import com.pte.scoring.internal.rubric.service.RubricReadService;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.internal.rubric.service.RubricSimulationService;
import com.pte.scoring.internal.rubric.workflow.dto.RubricStatusRequest;
import com.pte.scoring.internal.rubric.workflow.dto.RubricWriteRequest;
import com.pte.scoring.rubric.RubricScorer;
import com.pte.scoring.rubric.TraitScoreSet;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.security.SecurityRoles;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CODEC;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.JSON;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.editTask;
import static com.pte.shared.formula.FormulaBlock.number;
import static com.pte.shared.formula.FormulaBlock.operator;
import static com.pte.shared.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** A draft with a formula, through approval, to the same score from the simulator and the scorer. */
class ItemFormulaLifecycleTest {

    private static final String DI = "DESCRIBE_IMAGE";
    private static final List<FormulaBlock> FORMULA =
            List.of(variable("score:CONTENT"), operator("*"), number("10"));

    private final RubricWorkflowFixture fixture = new RubricWorkflowFixture();
    private final RubricResolver resolver = new RubricResolver(fixture.versions, CATALOG, CODEC,
            mock(ExamDefinitionService.class), org.mockito.Mockito.mock(com.pte.session.SessionService.class));

    @Test
    void anActivatedFormulaIsWhatTheSimulatorAndTheScorerUse() {
        String parameters = editTask(DI, task -> {
            ItemFormulaJson.encode(task.putArray(RubricConstants.PARAM_ITEM_FORMULA), FORMULA);
            task.put(RubricConstants.PARAM_ITEM_ROUNDING, "HALF_DOWN");
        });
        var author = fixture.caller(SecurityRoles.ACADEMIC_STAFF);
        var draft = fixture.commands.createDraft(new RubricWriteRequest(JSON.readTree(parameters), null), author);
        fixture.commands.changeStatus(draft.publicId(),
                new RubricStatusRequest(RubricStatusRequest.Action.SUBMIT, null, null, null), author);

        var changes = fixture.diffs.read(draft.publicId()).changes();
        assertThat(changes).extracting(change -> change.path() + "=" + change.afterValue()).containsExactly(
                "taskTypes." + DI + ".itemFormula=\"score:CONTENT * 10\"",
                "taskTypes." + DI + ".itemRounding=\"HALF_DOWN\"");

        var diff = fixture.diffs.read(draft.publicId());
        fixture.commands.activate(draft.publicId(), new RubricStatusRequest(RubricStatusRequest.Action.ACTIVATE, null,
                        diff.expectedActiveVersionPublicId(), diff.diffDigest()),
                fixture.caller(SecurityRoles.PLATFORM_ADMIN));

        Map<String, Integer> points = Map.of("CONTENT", 4, "PRONUNCIATION", 3, "ORAL_FLUENCY", 2);
        var version = fixture.rows.get(draft.publicId());
        int scored = RubricScorer.score(resolver.effectiveFor(version, DI), new TraitScoreSet(points, null))
                .itemScore();
        var simulated = new RubricSimulationService(fixture.versions, resolver).simulate(new RubricSimulationRequest(DI,
                null, Map.of("CONTENT", BigDecimal.valueOf(4), "PRONUNCIATION", BigDecimal.valueOf(3),
                "ORAL_FLUENCY", BigDecimal.valueOf(2)), null, null));

        assertThat(simulated.rubricVersionPublicId()).isEqualTo(draft.publicId());
        assertThat(simulated.rawScore()).isEqualTo(scored).isEqualTo(40);
        assertThat(simulated.scoreTrace().formula()).isEqualTo(FORMULA);

        var read = new RubricReadService(fixture.versions, CATALOG, resolver).getTaskType(DI, null);
        assertThat(read.itemFormula()).isEqualTo(FORMULA);
        assertThat(read.itemRounding().name()).isEqualTo("HALF_DOWN");
    }
}
