package com.pte.practice.internal.service.response;

import com.pte.practice.internal.dto.response.PracticeAnswerFeedback.ContentCount;
import com.pte.practice.internal.dto.response.PracticeAnswerFeedback.SpeechMeasure;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads what a machine-scored level rests on out of a stored score detail: the Azure score of Pronunciation and Oral
 * Fluency with the cut-offs the rubric version used, and the counted words of Read Aloud Content. The band is found
 * from the stored cut-offs the same way the scorer found it, so the student sees exactly why the level was given.
 */
final class PracticeMeasureReader {

    private static final String SPEECH = "speech";
    private static final String MAPPING = "azureBandMapping";
    private static final String READ_ALOUD_CONTENT = "readAloudContent";
    private static final String PRONUNCIATION = "PRONUNCIATION";
    private static final String ORAL_FLUENCY = "ORAL_FLUENCY";

    private PracticeMeasureReader() {
    }

    static Map<String, SpeechMeasure> speechMeasures(JsonNode detail) {
        JsonNode speech = detail.path(SPEECH);
        Map<String, SpeechMeasure> measures = new LinkedHashMap<>();
        if (!speech.isObject()) {
            return measures;
        }
        JsonNode mapping = speech.path(MAPPING);
        put(measures, PRONUNCIATION, speech.path("accuracy"), mapping.path("pronunciation"));
        put(measures, ORAL_FLUENCY, speech.path("oralFluencyInput"), mapping.path("oralFluency"));
        return measures;
    }

    static ContentCount contentCount(JsonNode detail) {
        JsonNode content = detail.path(READ_ALOUD_CONTENT);
        if (!content.path("wordCount").isNumber() || !content.path("achieved").isNumber()) {
            return null;
        }
        return new ContentCount(content.path("wordCount").asInt(), content.path("achieved").asInt(),
                content.path("replacements").asInt(0), content.path("omissions").asInt(0),
                content.path("insertions").asInt(0));
    }

    private static void put(Map<String, SpeechMeasure> measures, String trait, JsonNode value, JsonNode cutOffs) {
        if (!value.isNumber()) {
            return;
        }
        measures.put(trait, measure(value.asDouble(), cutOffs));
    }

    /** Highest band whose cut-off the score reaches; below every cut-off is band 0. */
    private static SpeechMeasure measure(double value, JsonNode cutOffs) {
        if (!cutOffs.isArray() || cutOffs.isEmpty()) {
            return new SpeechMeasure(value, null, null, null);
        }
        int band = 0;
        Double from = null;
        Double below = null;
        for (JsonNode cutOff : cutOffs) {
            double min = cutOff.path("min").asDouble();
            if (value >= min) {
                band = Math.max(band, cutOff.path("band").asInt());
                from = min;
            } else if (below == null || min < below) {
                below = min;
            }
        }
        return new SpeechMeasure(value, band, from, below);
    }
}
