package com.pte.reporting.internal.service;

import com.pte.reporting.domain.enums.Skill;
import com.pte.reporting.internal.constant.ReportingConstants;
import com.pte.reporting.internal.formula.TestFormulas;
import com.pte.reporting.internal.formula.version.AppliedFormula;
import com.pte.reporting.internal.service.explain.ExplanationFixtureBuilder;
import com.pte.scoring.ScoringService;
import com.pte.scoring.dto.response.ItemScoreTraceView;
import com.pte.scoring.dto.response.ItemTraceKind;
import com.pte.scoring.dto.response.ReportScoringAnswerView;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Schema 3 round-trips the formula with the scores; schema 1 and 2 still decode; any other schema is refused. */
class ReportSnapshotCodecTest {

    private static final JsonMapper JSON = JsonMapper.builder().findAndAddModules().build();
    private final ReportSnapshotCodec codec = new ReportSnapshotCodec(JSON);

    @Test
    void schemaThreeRoundTripKeepsHeaderScoresTraitsVersionsAndTraces() {
        ExplanationFixtureBuilder.Fixture fixture = ExplanationFixtureBuilder.allCases().build();
        ReportScoreAggregation aggregation = fixture.aggregationService(mock(ScoringService.class))
                .aggregateBatchFromInputs(Set.of(ExplanationFixtureBuilder.ATTEMPT_ID),
                        Map.of(ExplanationFixtureBuilder.ATTEMPT_ID, fixture.answers()))
                .get(ExplanationFixtureBuilder.ATTEMPT_ID);
        Map<UUID, ItemScoreTraceView> traces = fixture.traceService().traceItems(fixture.answers());
        ReportSnapshotCodec.Publication publication = new ReportSnapshotCodec.Publication(UUID.randomUUID(),
                UUID.randomUUID(), Instant.parse("2026-11-05T08:00:00Z"), 4, UUID.randomUUID());

        ReportSnapshot snapshot = codec.decode(codec.encode(publication, aggregation, fixture.answers(), traces));

        assertThat(snapshot.schemaVersion()).isEqualTo(ReportingConstants.SNAPSHOT_SCHEMA_VERSION_FORMULA);
        assertThat(ReportSnapshotCodec.traceAvailable(snapshot)).isTrue();
        assertThat(snapshot.publicationPublicId()).isEqualTo(publication.publicationPublicId());
        assertThat(snapshot.publishedAt()).isEqualTo(publication.publishedAt());
        assertThat(snapshot.cohortSize()).isEqualTo(4);
        assertThat(snapshot.examSnapshotPublicId()).isEqualTo(publication.examSnapshotPublicId());
        assertThat(snapshot.scoreTemplatePublicId()).isEqualTo(ExplanationFixtureBuilder.TEMPLATE_ID);
        assertThat(snapshot.scoreTemplateVersion()).isEqualTo(3);
        assertThat(snapshot.rubricVersionPublicId()).isEqualTo(fixture.pinnedVersion().getPublicId());
        assertThat(snapshot.scoreSummary()).usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(aggregation.summary());
        assertThat(snapshot.aggregationTrace()).usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(aggregation.trace());
        assertThat(snapshot.scoreInputs()).hasSize(fixture.answers().size());
        for (int i = 0; i < fixture.answers().size(); i++) {
            ReportScoringAnswerView input = fixture.answers().get(i);
            ReportSnapshotScoreInput saved = snapshot.scoreInputs().get(i);
            ItemScoreTraceView trace = traces.get(input.answerPublicId());
            assertThat(saved.answerPublicId()).isEqualTo(input.answerPublicId());
            assertThat(saved.selectedScore()).isEqualTo(input.selectedScore());
            assertThat(saved.traitScores()).isEqualTo(input.traitScores());
            assertThat(saved.rubricVersionPublicId()).isEqualTo(input.rubricVersionPublicId());
            assertThat(saved.wordCount()).isEqualTo(input.wordCount());
            assertThat(saved.traceKind()).isEqualTo(trace.kind());
            assertThat(saved.objectiveRuleCode()).isEqualTo(trace.objectiveRuleCode());
            assertThat(saved.itemTrace()).usingRecursiveComparison()
                    .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(trace.trace());
        }
        assertThat(snapshot.scoreInputs()).extracting(ReportSnapshotScoreInput::traceKind)
                .contains(ItemTraceKind.RUBRIC, ItemTraceKind.OBJECTIVE, ItemTraceKind.EXAMINER_SCORE,
                        ItemTraceKind.LEGACY_NO_TRACE);
    }

    @Test
    void schemaOneStillDecodesWithTheNewFieldsEmptyAndNoTrace() {
        ReportSnapshot snapshot = codec.decode(ExplanationFixtureBuilder.v1SnapshotJson());

        assertThat(snapshot.schemaVersion()).isEqualTo(ReportingConstants.SNAPSHOT_SCHEMA_VERSION_LEGACY);
        assertThat(ReportSnapshotCodec.traceAvailable(snapshot)).isFalse();
        assertThat(snapshot.rubricVersionPublicId()).isNull();
        assertThat(snapshot.aggregationTrace()).isNull();
        assertThat(snapshot.scoreSummary().skillScores().get(Skill.WRITING).score()).isEqualTo(81);
        assertThat(snapshot.scoreSummary().skillScores().get(Skill.READING).sufficientData()).isFalse();
        ReportSnapshotScoreInput input = snapshot.scoreInputs().getFirst();
        assertThat(input.selectedScore()).isEqualTo(81);
        assertThat(input.selectedScoreSource()).isEqualTo("EXAMINER");
        assertThat(input.traitScores()).isNull();
        assertThat(input.traceKind()).isNull();
        assertThat(input.itemTrace()).isNull();
        assertThat(snapshot.scoreSummary().skillScores().get(Skill.WRITING).scaleMin()).isEqualTo(10);
        assertThat(snapshot.scoreSummary().skillScores().get(Skill.WRITING).scaleMax()).isEqualTo(90);
    }

    @Test
    void schemaTwoStillDecodesOnTheTenToNinetyScale() {
        ObjectNode json = (ObjectNode) JSON.readTree(publish(TestFormulas.seeded()));
        json.put("schemaVersion", ReportingConstants.SNAPSHOT_SCHEMA_VERSION_TRACED);
        // Strip what did not exist then: the formula, its sums and inputs, and the scales.
        ObjectNode trace = (ObjectNode) json.get("aggregationTrace");
        trace.remove("formula");
        ObjectNode summarySkills = (ObjectNode) json.get("scoreSummary").get("skillScores");
        List<ObjectNode> nodes = new java.util.ArrayList<>();
        nodes.add((ObjectNode) trace.get("overall"));
        nodes.add((ObjectNode) json.get("scoreSummary").get("overall"));
        for (Skill skill : Skill.values()) {
            nodes.add((ObjectNode) trace.get("skills").get(skill.name()));
            nodes.add((ObjectNode) summarySkills.get(skill.name()));
        }
        nodes.forEach(node -> List.of("sums", "inputs", "scaleMin", "scaleMax").forEach(node::remove));

        ReportSnapshot snapshot = codec.decode(JSON.writeValueAsString(json));

        assertThat(ReportSnapshotCodec.traceAvailable(snapshot)).isTrue();
        assertThat(snapshot.aggregationTrace().formula()).isNull();
        assertThat(snapshot.aggregationTrace().skills().get(Skill.WRITING).sums()).isEmpty();
        assertThat(snapshot.scoreSummary().overall().scaleMax()).isEqualTo(90);
        assertThat(snapshot.scoreSummary().skillScores().values())
                .allSatisfy(score -> assertThat(score.scaleMin()).isEqualTo(10));
    }

    @Test
    void aPublishedReportKeepsTheFormulaItWasPublishedWith() {
        String first = publish(TestFormulas.seeded());
        String second = publish(TestFormulas.percent());

        ReportSnapshot old = codec.decode(first);
        ReportSnapshot recent = codec.decode(second);

        assertThat(old.aggregationTrace().formula().versionNo()).isEqualTo(1);
        assertThat(old.scoreSummary().overall().scaleMin()).isEqualTo(10);
        assertThat(recent.aggregationTrace().formula().versionNo()).isEqualTo(2);
        assertThat(recent.scoreSummary().overall().scaleMin()).isZero();
        assertThat(recent.scoreSummary().overall().scaleMax()).isEqualTo(100);
        assertThat(recent.scoreSummary().overall().score()).isNotEqualTo(old.scoreSummary().overall().score());
    }

    private String publish(AppliedFormula formula) {
        ExplanationFixtureBuilder.Fixture fixture = ExplanationFixtureBuilder.allCases().build();
        ReportScoreAggregation aggregation = fixture.aggregationService(mock(ScoringService.class), formula)
                .aggregateBatchFromInputs(Set.of(ExplanationFixtureBuilder.ATTEMPT_ID),
                        Map.of(ExplanationFixtureBuilder.ATTEMPT_ID, fixture.answers()))
                .get(ExplanationFixtureBuilder.ATTEMPT_ID);
        return codec.encode(new ReportSnapshotCodec.Publication(UUID.randomUUID(), UUID.randomUUID(),
                Instant.parse("2026-11-05T08:00:00Z"), 1, UUID.randomUUID()), aggregation, fixture.answers(),
                fixture.traceService().traceItems(fixture.answers()));
    }

    @Test
    void anyOtherSchemaVersionIsRejected() {
        for (int unsupported : List.of(0, 4, 99)) {
            ObjectNode json = (ObjectNode) JSON.readTree(ExplanationFixtureBuilder.v1SnapshotJson());
            json.put("schemaVersion", unsupported);

            assertThatThrownBy(() -> codec.decode(JSON.writeValueAsString(json)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage(ReportingConstants.SNAPSHOT_VERSION_UNSUPPORTED);
        }
    }

    @Test
    void aMissingSnapshotIsUnavailable() {
        assertThatThrownBy(() -> codec.decode(" ")).hasMessage(ReportingConstants.SNAPSHOT_UNAVAILABLE);
    }
}
