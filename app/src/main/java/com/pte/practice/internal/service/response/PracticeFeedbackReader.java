package com.pte.practice.internal.service.response;

import com.pte.practice.internal.constant.PracticeConstants;
import com.pte.practice.internal.dto.response.PracticeAnswerFeedback;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the student-facing feedback out of a stored AI score detail. Only the fields meant for the student are read:
 * reasons, quoted evidence, tips, word marks and what a machine-scored level rests on (never the prompt, the
 * transcript alignment or the provider's other raw numbers); a detail written before this feedback existed, or an
 * unreadable one, gives null and the answer still shows its score.
 */
public final class PracticeFeedbackReader {

    private static final String TRAIT_RATIONALES = "traitRationales";
    private static final String REASON = "reason";
    private static final String EVIDENCE = "evidence";
    private static final String TIPS = "tips";
    private static final String WORD_MARKS = "wordMarks";
    private static final String FORM_CHECK = "formCheck";
    private static final String FORM_TRAIT = "FORM";

    private PracticeFeedbackReader() {
    }

    public static PracticeAnswerFeedback read(JsonMapper jsonMapper, String detailJson) {
        if (detailJson == null || detailJson.isBlank()) {
            return null;
        }
        JsonNode detail;
        try {
            detail = jsonMapper.readTree(detailJson);
        } catch (JacksonException ex) {
            return null;
        }
        if (detail == null || !detail.isObject()) {
            return null;
        }
        Map<String, String> reasons = withFormReason(texts(detail.path(TRAIT_RATIONALES), REASON),
                detail.path(FORM_CHECK));
        List<String> tips = strings(detail.path(TIPS));
        List<PracticeAnswerFeedback.WordMark> marks = wordMarks(detail.path(WORD_MARKS));
        Map<String, String> evidence = texts(detail.path(TRAIT_RATIONALES), EVIDENCE);
        Map<String, PracticeAnswerFeedback.SpeechMeasure> measures = PracticeMeasureReader.speechMeasures(detail);
        PracticeAnswerFeedback.ContentCount content = PracticeMeasureReader.contentCount(detail);
        if (reasons.isEmpty() && tips.isEmpty() && marks.isEmpty() && evidence.isEmpty() && measures.isEmpty()
                && content == null) {
            return null;
        }
        return new PracticeAnswerFeedback(reasons, tips, marks, evidence, measures, content);
    }

    /**
     * Form of a written answer is counted in code, not by the model, so the model never explains it and the report
     * would otherwise give a reason for every criterion but the one that can zero the whole answer. The counts the
     * scorer stored (words, sentences, capitals, punctuation, bullets) are enough to say which rule decided, in the
     * same order the rubric applies them. It goes first, since a Form of 0 outweighs everything after it.
     */
    private static Map<String, String> withFormReason(Map<String, String> reasons, JsonNode formCheck) {
        if (!formCheck.isObject() || reasons.containsKey(FORM_TRAIT) || !formCheck.path("band").isNumber()) {
            return reasons;
        }
        Map<String, String> ordered = new LinkedHashMap<>();
        ordered.put(FORM_TRAIT, formReason(formCheck));
        ordered.putAll(reasons);
        return ordered;
    }

    private static String formReason(JsonNode check) {
        int words = check.path("wordCount").asInt(0);
        int sentences = check.path("sentenceCount").asInt(0);
        boolean singleSentence = check.path("requireSingleSentence").asBoolean(false);
        boolean mechanical = check.path("mechanicalRules").asBoolean(false);
        if (check.path("band").asInt(0) > 0) {
            return (singleSentence ? PracticeConstants.FORM_REASON_MET_ONE_SENTENCE : PracticeConstants.FORM_REASON_MET)
                    .formatted(words);
        }
        if (mechanical && check.path("allCaps").asBoolean(false)) {
            return PracticeConstants.FORM_REASON_ALL_CAPS;
        }
        if (mechanical && !check.path("hasPunctuation").asBoolean(true)) {
            return PracticeConstants.FORM_REASON_NO_PUNCTUATION;
        }
        if (mechanical && check.path("bulletOnly").asBoolean(false)) {
            return PracticeConstants.FORM_REASON_BULLETS;
        }
        if (singleSentence && sentences != 1) {
            return PracticeConstants.FORM_REASON_NOT_ONE_SENTENCE.formatted(sentences);
        }
        return PracticeConstants.FORM_REASON_LENGTH.formatted(words);
    }

    private static Map<String, String> texts(JsonNode rationales, String field) {
        Map<String, String> texts = new LinkedHashMap<>();
        if (rationales.isObject()) {
            for (Map.Entry<String, JsonNode> trait : rationales.properties()) {
                String text = trait.getValue().path(field).asText("").strip();
                if (!text.isEmpty()) {
                    texts.put(trait.getKey(), text);
                }
            }
        }
        return texts;
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        for (JsonNode value : array) {
            String text = value.isString() ? value.asText("").strip() : "";
            if (!text.isEmpty()) {
                values.add(text);
            }
        }
        return values;
    }

    private static List<PracticeAnswerFeedback.WordMark> wordMarks(JsonNode array) {
        List<PracticeAnswerFeedback.WordMark> marks = new ArrayList<>();
        for (JsonNode value : array) {
            String word = value.path("word").asText("");
            String mark = value.path("mark").asText("");
            if (!word.isBlank() && !mark.isBlank()) {
                marks.add(new PracticeAnswerFeedback.WordMark(word, mark));
            }
        }
        return marks;
    }
}
