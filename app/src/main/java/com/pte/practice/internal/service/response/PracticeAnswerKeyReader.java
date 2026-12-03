package com.pte.practice.internal.service.response;

import com.pte.practice.internal.domain.PracticeResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Reads the key of the answers {@link PracticeOptionVerdictReader} cannot mark option by option: highlight incorrect
 * words, re-order paragraphs and write from dictation. A key that is missing, unreadable or ambiguous gives an empty
 * list, so the screen shows the score alone rather than marking something wrong by mistake.
 */
public final class PracticeAnswerKeyReader {

    private static final String ORDER_INDEX = "orderIndex";
    private static final String TEXT = "text";

    private PracticeAnswerKeyReader() {
    }

    public static List<String> read(JsonMapper jsonMapper, PracticeResponse item) {
        if (item.getRendererKey() == null) {
            return List.of();
        }
        return switch (item.getRendererKey()) {
            case "HIGHLIGHT_INCORRECT_WORDS_V1" -> wordPositions(jsonMapper, item.getCorrectAnswerText());
            case "RE_ORDER_PARAGRAPHS_V1" -> paragraphLabels(jsonMapper, item);
            case "WRITE_FROM_DICTATION_V1" -> sentence(item.getCorrectAnswerText());
            default -> List.of();
        };
    }

    private static List<String> sentence(String correctAnswerText) {
        return correctAnswerText == null || correctAnswerText.isBlank() ? List.of() : List.of(correctAnswerText.strip());
    }

    private static List<String> wordPositions(JsonMapper jsonMapper, String correctAnswerText) {
        List<String> positions = new ArrayList<>();
        for (JsonNode position : array(jsonMapper, correctAnswerText)) {
            if (!position.isIntegralNumber() || position.asInt() < 0) {
                return List.of();
            }
            positions.add(String.valueOf(position.asInt()));
        }
        return positions;
    }

    /**
     * The key lists the paragraphs by their right position; the student saw them shuffled under other labels. The text
     * joins the two, so paragraphs that read the same cannot be told apart and give no key.
     */
    private static List<String> paragraphLabels(JsonMapper jsonMapper, PracticeResponse item) {
        List<JsonNode> key = array(jsonMapper, item.getObjectiveOptionsJson());
        List<JsonNode> shown = array(jsonMapper, item.getOptionsJson());
        List<String> labels = new ArrayList<>();
        for (JsonNode paragraph : key.stream()
                .sorted(Comparator.comparingInt(option -> option.path(ORDER_INDEX).asInt(-1))).toList()) {
            List<JsonNode> matches = shown.stream().filter(option -> text(option).equals(text(paragraph))).toList();
            if (matches.size() != 1) {
                return List.of();
            }
            labels.add(String.valueOf(matches.get(0).path(ORDER_INDEX).asInt(-1)));
        }
        return labels;
    }

    private static String text(JsonNode option) {
        return option.path(TEXT).asText("").strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** The elements of a JSON array; none when the text is not one. */
    private static List<JsonNode> array(JsonMapper jsonMapper, String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = jsonMapper.readTree(json);
            List<JsonNode> elements = new ArrayList<>();
            if (root != null && root.isArray()) {
                root.forEach(elements::add);
            }
            return elements;
        } catch (JacksonException ex) {
            return List.of();
        }
    }
}
