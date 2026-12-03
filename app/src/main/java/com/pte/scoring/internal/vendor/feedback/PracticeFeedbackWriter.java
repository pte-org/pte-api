package com.pte.scoring.internal.vendor.feedback;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.constant.ScoringConstants;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.AiScoringRequest;
import com.pte.scoring.internal.vendor.FeedbackLanguage;
import com.pte.scoring.internal.vendor.gemini.GeminiRequest;
import com.pte.scoring.internal.vendor.gemini.GeminiResponse;
import com.pte.scoring.internal.vendor.gemini.PromptUsed;
import com.pte.scoring.internal.vendor.gemini.StructuredModelClient;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.TaskRubric;
import com.pte.scoring.rubric.TraitDefinition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Makes sure an AI-scored practice answer carries feedback. A scorer that wrote feedback is left alone; a speaking
 * answer scored by Azure and code alone gets one text-only model call that explains the scores from Azure's transcript
 * and never changes them; a recording with no speech gets a fixed "no speech heard" note without a call. A model that
 * returns no real text is asked again, then the scoring fails retryably, so no score is stored without feedback.
 */
@Component
@ConditionalOnProperty(name = "scoring.ai.provider", havingValue = "azure-gemini")
public class PracticeFeedbackWriter {

    static final int MAX_ATTEMPTS = 3;
    static final String FEEDBACK_MODEL = "feedbackModel";
    private static final int MAX_DETAIL_CHARS = 2_000;
    private static final Pattern HAS_WORD = Pattern.compile("\\p{L}");
    private static final List<String> WORD_DETAIL_KEYS = List.of("omittedWords", "wordErrors", "missingTokens",
            "extraTokens");

    private final StructuredModelClient model;
    private final JsonMapper json;

    public PracticeFeedbackWriter(StructuredModelClient model, JsonMapper json) {
        this.model = model;
        this.json = json;
    }

    /** {@code scored} with feedback; {@code request} carries the rubric the answer was scored with. */
    public AiScoreResult complete(AiScoringRequest request, AiScoreResult scored) {
        if (hasWords(scored.feedback()) || request.rubric() == null
                || !PracticeFeedbackPrompts.taskTypes().contains(request.taskType())) {
            return scored;
        }
        if (scored.transcript() == null || scored.transcript().isBlank()) {
            return withFeedback(scored, FeedbackLanguage.english() ? ScoringConstants.PRACTICE_NO_SPEECH_FEEDBACK_EN
                    : ScoringConstants.PRACTICE_NO_SPEECH_FEEDBACK_VI, readDetail(scored));
        }
        TaskRubric task = request.rubric().effectiveTask();
        GeminiRequest call = new GeminiRequest(PracticeFeedbackPrompts.system(task), userText(request, scored),
                PracticeFeedbackPrompts.schema(task), List.of(), null, PracticeFeedbackPrompts.keyOf(task.taskType()))
                .withLockedSectionsOf(PracticeFeedbackPrompts.document(task));
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            GeminiResponse response = model.generate(call);
            JsonNode content = response.content();
            String feedback = text(content, PracticeFeedbackPrompts.FEEDBACK);
            if (hasWords(feedback)) {
                ObjectNode detail = readDetail(scored);
                copy(content, detail, PracticeFeedbackPrompts.TIPS);
                copy(content, detail, PracticeFeedbackPrompts.TRAIT_RATIONALES);
                detail.put(FEEDBACK_MODEL, response.modelVersion());
                if (response.prompt() != null) {
                    detail.set(PromptUsed.DETAIL_KEY, json.valueToTree(response.prompt()));
                }
                return withFeedback(scored, feedback, detail);
            }
        }
        throw new AiProviderException(AiFailureReason.PROVIDER_RESPONSE_INVALID,
                ScoringConstants.PRACTICE_FEEDBACK_INVALID);
    }

    /** The answer as data: task, source text, Azure's transcript, every trait score on its scale, word errors. */
    private String userText(AiScoringRequest request, AiScoreResult scored) {
        EffectiveRubric rubric = request.rubric();
        StringBuilder text = new StringBuilder("TASK: ").append(request.taskType()).append("\n\n");
        block(text, "SOURCE TEXT", request.promptText());
        block(text, "REFERENCE", request.referenceAnswerText());
        block(text, "ACCEPTED ANSWERS", request.correctAnswerText());
        block(text, "TRANSCRIPT (heard by Azure Speech)", scored.transcript());
        StringBuilder scores = new StringBuilder();
        Integer wordCount = wordCount(scored);
        for (TraitDefinition trait : rubric.effectiveTask().traits()) {
            Integer value = scored.subScores().get(trait.key());
            scores.append(trait.key()).append(" (").append(trait.displayNameEn()).append("): ")
                    .append(value == null ? "-" : value).append(" / ").append(rubric.maxOf(trait, wordCount))
                    .append('\n');
        }
        scores.append("ITEM SCORE: ").append(scored.rawScore()).append(" / 100");
        block(text, "SCORES (final, do not change)", scores.toString());
        block(text, "WORD ERRORS", wordErrors(scored));
        return text.toString().strip();
    }

    private static void block(StringBuilder text, String label, String value) {
        if (value != null && !value.isBlank()) {
            text.append(label).append(":\n").append(value.strip()).append("\n\n");
        }
    }

    private String wordErrors(AiScoreResult scored) {
        ObjectNode detail = readDetail(scored);
        StringBuilder errors = new StringBuilder();
        for (String key : WORD_DETAIL_KEYS) {
            JsonNode value = detail.get(key);
            if (value != null && !value.isNull() && !value.isEmpty()) {
                errors.append(key).append(": ").append(value).append('\n');
            }
        }
        String all = errors.toString().strip();
        return all.length() > MAX_DETAIL_CHARS ? all.substring(0, MAX_DETAIL_CHARS) : all;
    }

    private Integer wordCount(AiScoreResult scored) {
        JsonNode count = readDetail(scored).get(ScoringConstants.DETAIL_WORD_COUNT);
        return count != null && count.isInt() ? count.intValue() : null;
    }

    private ObjectNode readDetail(AiScoreResult scored) {
        if (scored.detailJson() != null && !scored.detailJson().isBlank()) {
            JsonNode detail = json.readTree(scored.detailJson());
            if (detail instanceof ObjectNode object) {
                return object;
            }
        }
        return json.createObjectNode();
    }

    private AiScoreResult withFeedback(AiScoreResult scored, String feedback, ObjectNode detail) {
        return new AiScoreResult(scored.rawScore(), Map.copyOf(scored.subScores()), feedback,
                scored.providerCategory(), scored.provider(), scored.model(), scored.providerVersion(),
                scored.transcript(), json.writeValueAsString(detail), scored.fallback(),
                scored.rubricVersionPublicId());
    }

    private static void copy(JsonNode content, ObjectNode detail, String field) {
        JsonNode value = content == null ? null : content.get(field);
        if (value != null && !value.isNull()) {
            detail.set(field, value);
        }
    }

    private static String text(JsonNode content, String field) {
        JsonNode value = content == null ? null : content.get(field);
        return value != null && value.isString() ? value.asText("").strip() : "";
    }

    private static boolean hasWords(String text) {
        return text != null && HAS_WORD.matcher(text).find();
    }
}
