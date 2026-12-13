package com.pte.reporting.internal.service;

import com.pte.reporting.domain.enums.Skill;
import com.pte.reporting.internal.constant.ReportingConstants;
import com.pte.scoring.dto.response.ItemScoreTraceView;
import com.pte.scoring.dto.response.ReportScoringAnswerView;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Writes schema-3 snapshots and reads schema 1 to 3. A schema-1 snapshot (published before score explanations)
 * decodes with the trace fields null and {@link #traceAvailable} false. Scores of schema 1 and 2 are on the 10-90
 * scale, which is filled in on reading; any other schema version is rejected.
 */
@Component
public class ReportSnapshotCodec {

    private final ObjectMapper objectMapper;

    public ReportSnapshotCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Header fields of one published report; the scores come from {@code aggregation}. */
    public record Publication(UUID publicationPublicId, UUID publishedByPublicId, Instant publishedAt,
                              int cohortSize, UUID examSnapshotPublicId) {
    }

    public String encode(Publication publication, ReportScoreAggregation aggregation,
            List<ReportScoringAnswerView> inputs, Map<UUID, ItemScoreTraceView> itemTraces) {
        List<ReportSnapshotScoreInput> savedInputs = inputs.stream()
                .map(input -> toSnapshotInput(input, itemTraces.get(input.answerPublicId()))).toList();
        ReportSnapshot snapshot = new ReportSnapshot(ReportingConstants.SNAPSHOT_SCHEMA_VERSION_FORMULA,
                publication.publicationPublicId(), publication.publishedByPublicId(), publication.publishedAt(),
                publication.cohortSize(), publication.examSnapshotPublicId(),
                aggregation.context().examDefinitionPublicId(), aggregation.context().examDefinitionVersion(),
                aggregation.summary(), savedInputs, aggregation.rubricVersionPublicId(), aggregation.trace());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JacksonException ex) {
            throw new IllegalStateException(ReportingConstants.SNAPSHOT_SERIALIZATION_FAILED, ex);
        }
    }

    public ReportSnapshot decode(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalStateException(ReportingConstants.SNAPSHOT_UNAVAILABLE);
        }
        try {
            ReportSnapshot snapshot = objectMapper.readValue(json, ReportSnapshot.class);
            if (snapshot == null || !isSupported(snapshot.schemaVersion()) || snapshot.scoreSummary() == null) {
                throw new IllegalStateException(ReportingConstants.SNAPSHOT_VERSION_UNSUPPORTED);
            }
            return snapshot.schemaVersion() < ReportingConstants.SNAPSHOT_SCHEMA_VERSION_FORMULA
                    ? onLegacyScale(snapshot) : snapshot;
        } catch (JacksonException ex) {
            throw new IllegalStateException(ReportingConstants.SNAPSHOT_UNAVAILABLE, ex);
        }
    }

    /** Whether the snapshot carries the aggregation trace (schema 2 or later); a schema-1 snapshot has scores only. */
    public static boolean traceAvailable(ReportSnapshot snapshot) {
        return snapshot.schemaVersion() >= ReportingConstants.SNAPSHOT_SCHEMA_VERSION_TRACED
                && snapshot.aggregationTrace() != null;
    }

    private static boolean isSupported(int schemaVersion) {
        return schemaVersion >= ReportingConstants.SNAPSHOT_SCHEMA_VERSION_LEGACY
                && schemaVersion <= ReportingConstants.SNAPSHOT_SCHEMA_VERSION_FORMULA;
    }

    private static ReportSnapshot onLegacyScale(ReportSnapshot snapshot) {
        AttemptScoreSummary summary = snapshot.scoreSummary();
        Map<Skill, SkillScore> skills = new EnumMap<>(Skill.class);
        if (summary.skillScores() != null) {
            summary.skillScores().forEach((skill, score) -> skills.put(skill, onLegacyScale(score)));
        }
        AttemptScoreSummary scaled = new AttemptScoreSummary(onLegacyScale(summary.overall()), skills);
        return new ReportSnapshot(snapshot.schemaVersion(), snapshot.publicationPublicId(),
                snapshot.publishedByPublicId(), snapshot.publishedAt(), snapshot.cohortSize(),
                snapshot.examSnapshotPublicId(), snapshot.scoreTemplatePublicId(), snapshot.scoreTemplateVersion(),
                scaled, snapshot.scoreInputs(), snapshot.rubricVersionPublicId(), snapshot.aggregationTrace());
    }

    private static SkillScore onLegacyScale(SkillScore score) {
        return score == null ? null
                : score.withScale(ReportingConstants.LEGACY_SCALE_MIN, ReportingConstants.LEGACY_SCALE_MAX);
    }

    private static ReportSnapshotScoreInput toSnapshotInput(ReportScoringAnswerView input, ItemScoreTraceView trace) {
        return new ReportSnapshotScoreInput(input.answerPublicId(), input.examDefinitionPublicId(), input.taskType(),
                input.section(), input.scoringMethod(), input.aiRawScore(), input.aiProviderCategory(),
                input.aiProvider(), input.aiModel(), input.aiProviderVersion(), input.examinerScore(),
                input.selectedScoreSource(), input.selectedScore(), input.traitScores(),
                input.rubricVersionPublicId(), input.wordCount(), trace == null ? null : trace.kind(),
                trace == null ? null : trace.objectiveRuleCode(), trace == null ? null : trace.trace());
    }
}
