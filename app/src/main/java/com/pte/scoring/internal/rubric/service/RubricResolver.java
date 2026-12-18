package com.pte.scoring.internal.rubric.service;

import com.pte.assessment.ExamDefinitionService;
import com.pte.session.SessionService;
import com.pte.scoring.domain.ScoringRubricVersion;
import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.internal.rubric.repository.ScoringRubricVersionRepository;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.rubric.TaskRubric;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Builds the {@link EffectiveRubric} of a task type from a stored rubric version: the numbers (weights, Form bands,
 * gates, Azure mapping version) come ONLY from the version row's {@code parameters}; the catalog supplies the trait
 * structure, scales and descriptions. {@link RubricCatalog#defaultParameters} is never consulted, so changing code
 * defaults never changes the effective rubric of an existing version. The row also stores the trait scales it was
 * authored against; if the catalog's scale of a trait no longer matches (a later code change to a maximum), resolving
 * fails closed with {@link RubricConstants#RUBRIC_VERSION_SCALE_DRIFT} instead of silently rescaling the version
 * (the expected scales are the catalog's, or the version's own where its level rules let it change them).
 *
 * <p>Scoring jobs resolve the rubric when the job executes, not when it is queued: a worker reads the version pinned
 * on the exam the answer belongs to ({@link #resolveForExam}) at that moment, and practice, which has no exam,
 * uses the ACTIVE version ({@link #resolveActiveVersion}). The exam is pinned when its paper is generated; an exam
 * made before that pin existed uses the pin of its exam definition, and without either the ACTIVE version applies. A
 * pin naming a version that cannot be read fails closed instead of falling back. There is no separate deployment
 * procedure for jobs in flight.
 */
@Service
public class RubricResolver {

    private final ScoringRubricVersionRepository versionRepository;
    private final RubricCatalog catalog;
    private final RubricParametersCodec codec;
    private final ExamDefinitionService examDefinitions;
    private final SessionService sessions;

    public RubricResolver(ScoringRubricVersionRepository versionRepository, RubricCatalog catalog,
                          RubricParametersCodec codec, ExamDefinitionService examDefinitions,
                          SessionService sessions) {
        this.versionRepository = versionRepository;
        this.catalog = catalog;
        this.codec = codec;
        this.examDefinitions = examDefinitions;
        this.sessions = sessions;
    }

    /** The rubric an exam answer is scored with: the version pinned by {@link #examPin}, else the ACTIVE one. */
    @Transactional(readOnly = true)
    public ResolvedRubric resolveForExam(UUID sessionPublicId, UUID examDefinitionPublicId, String taskType) {
        UUID pinned = examPin(sessionPublicId, examDefinitionPublicId);
        ScoringRubricVersion version = pinned == null ? loadActive() : load(pinned);
        return new ResolvedRubric(version.getPublicId(), effectiveFor(version, taskType));
    }

    /**
     * The one place that orders the pins of an exam: its own pin (set when the paper was generated), else the pin of
     * its exam definition (exams made before the exam pin existed), else null, which callers read as the ACTIVE version.
     */
    @Transactional(readOnly = true)
    public UUID examPin(UUID sessionPublicId, UUID examDefinitionPublicId) {
        return sessions.rubricVersionOf(sessionPublicId).orElseGet(() -> examDefinitionPublicId == null ? null
                : examDefinitions.getByPublicId(examDefinitionPublicId).rubricVersionPublicId());
    }

    /** The rubric a practice answer is scored with: the ACTIVE version. */
    @Transactional(readOnly = true)
    public ResolvedRubric resolveActiveVersion(String taskType) {
        ScoringRubricVersion version = loadActive();
        return new ResolvedRubric(version.getPublicId(), effectiveFor(version, taskType));
    }

    /** The ACTIVE version's id, which a practice session pins when it starts. */
    @Transactional(readOnly = true)
    public UUID activeVersionPublicId() {
        return loadActive().getPublicId();
    }

    /** The rubric of a pinned version (exam definitions pin {@code rubricVersionPublicId}). */
    @Transactional(readOnly = true)
    public EffectiveRubric resolve(UUID versionPublicId, String taskType) {
        return effectiveFor(load(versionPublicId), taskType);
    }

    public EffectiveRubric effectiveFor(ScoringRubricVersion version, String taskType) {
        TaskRubric task = catalog.find(taskType)
                .orElseThrow(() -> new RubricVersionException(HttpStatus.NOT_FOUND,
                        RubricConstants.RUBRIC_TASK_TYPE_UNKNOWN));
        return build(task, codec.decode(version.getParameters()));
    }

    /** Every catalog task type in catalog order, decoding the version's parameters once. */
    public Map<String, EffectiveRubric> effectiveRubrics(ScoringRubricVersion version) {
        StoredRubricParameters stored = codec.decode(version.getParameters());
        Map<String, EffectiveRubric> result = new LinkedHashMap<>();
        catalog.all().forEach(task -> result.put(task.taskType(), build(task, stored)));
        return result;
    }

    private ScoringRubricVersion load(UUID versionPublicId) {
        return versionRepository.findByPublicId(versionPublicId)
                .orElseThrow(() -> new RubricVersionException(HttpStatus.NOT_FOUND,
                        RubricConstants.RUBRIC_VERSION_NOT_FOUND));
    }

    private ScoringRubricVersion loadActive() {
        return versionRepository.findByStatus(RubricVersionStatus.ACTIVE)
                .orElseThrow(() -> new RubricVersionException(HttpStatus.NOT_FOUND,
                        RubricConstants.RUBRIC_VERSION_NO_ACTIVE));
    }

    private static EffectiveRubric build(TaskRubric task, StoredRubricParameters stored) {
        RubricParameters parameters = stored.taskTypes().get(task.taskType());
        if (parameters == null) {
            throw new RubricVersionException(HttpStatus.INTERNAL_SERVER_ERROR,
                    RubricConstants.RUBRIC_VERSION_TASK_TYPE_MISSING);
        }
        if (!LevelParametersValidator.expectedScales(task, parameters)
                .equals(stored.traitScales().get(task.taskType()))) {
            throw new RubricVersionException(HttpStatus.INTERNAL_SERVER_ERROR,
                    RubricConstants.RUBRIC_VERSION_SCALE_DRIFT);
        }
        return new EffectiveRubric(task, parameters);
    }
}
