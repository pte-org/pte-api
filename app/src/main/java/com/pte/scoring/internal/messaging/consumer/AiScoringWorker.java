package com.pte.scoring.internal.messaging.consumer;

import com.pte.scoring.domain.AiEvaluation;
import com.pte.scoring.domain.ScoringDomainConstants;
import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.scoring.internal.service.objective.AnswerContentReader;
import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.domain.enums.AiProviderCategory;
import com.pte.scoring.internal.config.AiProviderProperties;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.messaging.job.AiScoringJob;
import com.pte.scoring.internal.repository.AiEvaluationRepository;
import com.pte.scoring.internal.rubric.service.ResolvedRubric;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.internal.service.ai.AiScoringResultPersistenceService;
import com.pte.scoring.internal.service.ai.ScoringPromptPins;
import com.pte.scoring.internal.vendor.AiAnswerScorer;
import com.pte.scoring.internal.vendor.AiJobBudget;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.AiScoringRequest;
import com.pte.scoring.internal.vendor.EssayScoringClient;
import com.pte.scoring.internal.vendor.SpeechScoringClient;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import com.pte.shared.exception.DomainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Consumes {@link AiScoringJob} from the RabbitMQ work queue. The job carries
 * identifiers and a dispatch token only; the candidate's answer is read from
 * the scoring row, and the worker acts only while that row still awaits the
 * job's token. Every AI-scored task type — {@code WRITE_ESSAY} included — goes
 * straight to {@code SCORED}; a host's own score is recorded separately via
 * {@code ScoringReviewService.submitTeacherScore} and never gates this.
 *
 * <p>Vendor calls run inside one {@link AiJobBudget}. Transient failures are
 * retried per HTTP call by the client's {@code ProviderGuard}, never by the
 * container — a container retry would call every vendor again and pay twice.
 * An {@link AiProviderException} that survives marks the answer failed with
 * its reason; any other exception rejects the message to the DLQ, where
 * {@link #onDeadLettered} marks it failed as {@code INTERNAL_ERROR}.
 *
 * <p>A rubric-scored task type is scored with the rubric version pinned on the
 * answer's exam definition, resolved when the job runs (not when it was
 * queued). It needs a task-specific scorer: the generic clients never score
 * it, and a rubric that cannot be resolved fails the answer.
 */
@Component
public class AiScoringWorker {

    private static final Logger log = LoggerFactory.getLogger(AiScoringWorker.class);

    /** What a never-answered task scores: 0 without paying a vendor, for every AI-scored task type. */
    private static final AiScoreResult BLANK_ANSWER_RESULT = new AiScoreResult(0, Map.of(),
            ScoringDomainConstants.AI_BLANK_ANSWER_FEEDBACK, AiProviderCategory.REAL,
            ScoringDomainConstants.AI_BLANK_ANSWER_PROVIDER, null, null);

    private final AiEvaluationRepository scoringAnswerRepository;
    private final SpeechScoringClient speechScoringClient;
    private final EssayScoringClient essayScoringClient;
    private final Map<String, AiAnswerScorer> scorersByTaskType;
    private final AiScoringResultPersistenceService resultPersistenceService;
    private final Clock clock;
    private final AiProviderProperties properties;
    private final AnswerContentReader contentReader;
    private final RubricResolver rubricResolver;
    private final AiCapabilityGate aiCapabilityGate;
    private final ScoringPromptPins promptPins;

    @Autowired
    public AiScoringWorker(AiEvaluationRepository scoringAnswerRepository, SpeechScoringClient speechScoringClient,
                           EssayScoringClient essayScoringClient, ObjectProvider<AiAnswerScorer> scorers,
                           AiScoringResultPersistenceService resultPersistenceService, Clock clock,
                           AiProviderProperties properties, AnswerContentReader contentReader,
                           RubricResolver rubricResolver, AiCapabilityGate aiCapabilityGate,
                           ScoringPromptPins promptPins) {
        this(scoringAnswerRepository, speechScoringClient, essayScoringClient, scorers.orderedStream().toList(),
                resultPersistenceService, clock, properties, contentReader, rubricResolver, aiCapabilityGate,
                promptPins);
    }

    /**
     * {@code scorers} are the task-specific scorers of the active provider; a task type none of them
     * names is scored by the generic speech or essay client.
     */
    public AiScoringWorker(AiEvaluationRepository scoringAnswerRepository, SpeechScoringClient speechScoringClient,
                           EssayScoringClient essayScoringClient, List<AiAnswerScorer> scorers,
                           AiScoringResultPersistenceService resultPersistenceService, Clock clock,
                           AiProviderProperties properties, AnswerContentReader contentReader,
                           RubricResolver rubricResolver, AiCapabilityGate aiCapabilityGate,
                           ScoringPromptPins promptPins) {
        this.contentReader = contentReader;
        this.rubricResolver = rubricResolver;
        this.scoringAnswerRepository = scoringAnswerRepository;
        this.speechScoringClient = speechScoringClient;
        this.essayScoringClient = essayScoringClient;
        this.scorersByTaskType = byTaskType(scorers);
        this.resultPersistenceService = resultPersistenceService;
        this.clock = clock;
        this.properties = properties;
        this.aiCapabilityGate = aiCapabilityGate;
        this.promptPins = promptPins;
    }

    private static Map<String, AiAnswerScorer> byTaskType(List<AiAnswerScorer> scorers) {
        Map<String, AiAnswerScorer> table = new HashMap<>();
        for (AiAnswerScorer scorer : scorers) {
            for (String taskType : scorer.taskTypes()) {
                if (table.putIfAbsent(taskType, scorer) != null) {
                    throw new IllegalStateException(String.format(ScoringConstants.AI_SCORER_DUPLICATE, taskType));
                }
            }
        }
        return Map.copyOf(table);
    }

    @RabbitListener(queues = ScoringConstants.AI_SCORING_QUEUE, containerFactory = "scoringRabbitListenerContainerFactory")
    public void onAiScoringJob(AiScoringJob job) {
        Long token = job.dispatchToken();
        if (token == null) {
            return; // Queued before dispatch tokens; the row is re-sent as stale on the host's next request.
        }
        if (!aiCapabilityGate.isEnabled(AiCapability.EXAM_SCORING)) {
            // Gate is off: mark as AI_DISABLED without calling vendor
            AiEvaluation answer = scoringAnswerRepository.findByAnswerPublicId(job.answerPublicId()).orElse(null);
            if (answer != null) {
                try {
                    if (answer.isAwaitingAiResult(job.tenantId(), job.sessionPublicId(), job.attemptPublicId(), token)) {
                        resultPersistenceService.markScoringFailed(job.answerPublicId(), job.attemptPublicId(), job.tenantId(),
                                job.sessionPublicId(), token, AiFailureReason.AI_DISABLED);
                    }
                } catch (Exception ex) {
                    log.debug("Error checking answer state during AI_DISABLED: {}", ex.getMessage());
                }
            }
            return;
        }
        // A terminal row or a newer dispatch both fail this check — redelivery never re-calls the vendor.
        AiEvaluation answer = scoringAnswerRepository.findByAnswerPublicId(job.answerPublicId())
                .filter(row -> row.isAwaitingAiResult(job.tenantId(), job.sessionPublicId(), job.attemptPublicId(),
                        token))
                .orElse(null);
        if (answer == null) {
            return;
        }
        if (resultPersistenceService.isPublicationLocked(job.tenantId(), job.sessionPublicId())) {
            return;
        }

        SubmittedAnswerView content = contentReader.one(job.answerPublicId(), job.tenantId()).orElse(null);
        if (content == null) {
            log.warn("AI scoring skipped for answer {}: the submitted answer is gone", job.answerPublicId());
            return;
        }
        if (content.payload() == null || content.payload().isBlank()) {
            resultPersistenceService.persistAiScore(job.answerPublicId(), job.attemptPublicId(), job.tenantId(),
                    job.sessionPublicId(), token, BLANK_ANSWER_RESULT);
            return;
        }
        AiScoreResult result;
        try {
            result = AiJobBudget.run(clock, Duration.ofMillis(properties.getJobBudgetMs()),
                    () -> callVendor(job.scoringMethod(), answer, content));
        } catch (AiProviderException ex) {
            log.warn("AI scoring failed for answer {}: {}", job.answerPublicId(), ex.getReason());
            resultPersistenceService.markScoringFailed(job.answerPublicId(), job.attemptPublicId(), job.tenantId(),
                    job.sessionPublicId(), token, ex.getReason());
            return;
        }
        resultPersistenceService.persistAiScore(job.answerPublicId(), job.attemptPublicId(), job.tenantId(),
                job.sessionPublicId(), token, result);
    }

    @RabbitListener(queues = ScoringConstants.AI_SCORING_DLQ, containerFactory = "scoringDeadLetterContainerFactory")
    public void onDeadLettered(AiScoringJob job) {
        if (job.dispatchToken() == null) {
            return;
        }
        resultPersistenceService.markScoringFailed(job.answerPublicId(), job.attemptPublicId(), job.tenantId(),
                job.sessionPublicId(), job.dispatchToken(), AiFailureReason.INTERNAL_ERROR);
    }

    /**
     * A rubric task type goes to its scorer with the rubric resolved now; any other task type to its scorer, or else
     * switches on the {@code scoringMethod} resolved once at dispatch time from the pinned ScoreTemplate (spec FR-07),
     * not re-derived from task type here.
     */
    private AiScoreResult callVendor(String scoringMethod, AiEvaluation evaluation, SubmittedAnswerView answer) {
        AiAnswerScorer scorer = scorersByTaskType.get(answer.taskType());
        if (ScoringConstants.RUBRIC_SCORED_TASK_TYPES.contains(answer.taskType())) {
            if (scorer == null) {
                throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE,
                        ScoringConstants.AI_RUBRIC_SCORER_UNAVAILABLE);
            }
            ResolvedRubric rubric = resolveRubric(evaluation, answer.taskType());
            // The scorers send the stored prompt keyed by task type; the whole session keeps one version of it.
            UUID promptVersion = promptPins.pin(evaluation.getTenantId(), evaluation.getSessionPublicId(),
                    answer.taskType()).orElse(null);
            return scorer.score(request(answer, rubric, promptVersion));
        }
        if (scorer != null) {
            return scorer.score(request(answer, null, null));
        }
        return switch (scoringMethod) {
            case "AI_SPEECH" -> speechScoringClient.score(answer.payload(), answer.correctAnswerText(),
                    answer.tenantId());
            case "AI_TEXT" -> essayScoringClient.score(answer.payload(), answer.correctAnswerText());
            default -> throw new IllegalArgumentException(
                    String.format(ScoringConstants.UNSUPPORTED_AI_TASK_TYPE, answer.taskType()));
        };
    }

    /** A pinned version that is missing, drifted or unreadable fails the answer; it never falls back to a default. */
    private ResolvedRubric resolveRubric(AiEvaluation evaluation, String taskType) {
        try {
            return rubricResolver.resolveForExam(evaluation.getSessionPublicId(), evaluation.getExamDefinitionPublicId(),
                    taskType);
        } catch (DomainException ex) {
            throw new AiProviderException(ScoringConstants.AI_RUBRIC_UNRESOLVED, ex);
        }
    }

    private static AiScoringRequest request(SubmittedAnswerView answer, ResolvedRubric rubric, UUID promptVersion) {
        return new AiScoringRequest(answer.taskType(), answer.payload(), answer.promptText(),
                answer.referenceAnswerText(), answer.correctAnswerText(), answer.imagePromptRef(),
                answer.minWordCount(), answer.maxWordCount(), answer.tenantId(),
                rubric == null ? null : rubric.rubric(), rubric == null ? null : rubric.versionPublicId(), promptVersion);
    }
}
