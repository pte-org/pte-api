package com.pte.scoring.internal.service.objective;

import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Scores objective answers against a frozen textual reference (typed gaps, highlighted words, dictation). */
class ReferenceAnswerScorer {

    private final JsonMapper jsonMapper;

    ReferenceAnswerScorer(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /**
     * Listening fill-blanks use a positional JSON string array in
     * {@code correctAnswerText}; the submitted payload is the same positions
     * joined with commas. A malformed reference is unscorable and therefore
     * fails closed at zero instead of accidentally awarding a perfect score. Both sides are compared ignoring case
     * unless the policy asks for it.
     */
    int scoreListeningFillBlanks(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        boolean caseSensitive = policy.caseSensitive();
        List<String> expected = parseListeningFillBlankReference(answer.correctAnswerText(), caseSensitive);
        if (expected.isEmpty()) {
            return 0;
        }
        List<String> submitted = parseListeningFillBlankPayload(answer.payload(), caseSensitive);
        int correctGaps = 0;
        for (int i = 0; i < expected.size(); i++) {
            if (i < submitted.size() && expected.get(i).equals(submitted.get(i))) {
                correctGaps++;
            }
        }
        return policy.partial(correctGaps, expected.size());
    }

    /**
     * Highlight-incorrect-words uses zero-based transcript token positions, scored by the policy like multiple
     * choice; the default (Pearson) is +1 for each expected selection and -1 for each unexpected one, floored at 0.
     */
    int scoreHighlightIncorrectWords(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        List<Integer> expected = parseHighlightIncorrectReference(answer.correctAnswerText());
        if (expected.isEmpty()) {
            return 0;
        }
        Set<Integer> expectedIndexes = new HashSet<>(expected);
        Set<Integer> submitted = OrderIndexPayload.parsePayloadAsOrderIndexSet(answer.payload());
        int correctSelections = 0;
        int incorrectSelections = 0;
        for (Integer selected : submitted) {
            if (expectedIndexes.contains(selected)) {
                correctSelections++;
            } else {
                incorrectSelections++;
            }
        }
        return policy.choices(correctSelections, incorrectSelections, expectedIndexes.size());
    }

    /**
     * Write-from-dictation awards partial credit by the number of reference words written. Punctuation at token
     * boundaries is removed and case ignored unless the policy asks for it. IN_ORDER (default) counts the words kept
     * in order (LCS), so reordered or duplicated words do not count; ANY_ORDER counts each reference word once,
     * wherever it is.
     */
    int scoreWriteFromDictation(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        List<String> expected = tokenizeDictation(answer.correctAnswerText(), policy.caseSensitive());
        if (expected.isEmpty()) {
            return 0;
        }
        List<String> submitted = tokenizeDictation(answer.payload(), policy.caseSensitive());
        int matchedWords = policy.wordOrder() == ObjectiveRulePolicy.WordOrder.IN_ORDER
                ? longestCommonSubsequenceLength(expected, submitted) : sharedWordCount(expected, submitted);
        return policy.partial(matchedWords, expected.size());
    }

    private List<String> parseListeningFillBlankReference(String reference, boolean caseSensitive) {
        if (reference == null || reference.isBlank()) {
            return List.of();
        }
        try {
            List<String> values = jsonMapper.readValue(reference, new TypeReference<List<String>>() {
            });
            if (values == null || values.isEmpty()) {
                return List.of();
            }
            for (String value : values) {
                if (value == null || value.isBlank() || value.contains(",")) {
                    return List.of();
                }
            }
            // Same normalisation as the submitted side, so "London" or " Hydrogen " in the key still match.
            return values.stream().map(value -> normalizeGapValue(value, caseSensitive)).toList();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<Integer> parseHighlightIncorrectReference(String reference) {
        if (reference == null || reference.isBlank()) {
            return List.of();
        }
        try {
            List<Integer> values = jsonMapper.readValue(reference, new TypeReference<List<Integer>>() {
            });
            if (values == null || values.isEmpty()) {
                return List.of();
            }
            Set<Integer> seen = new HashSet<>();
            for (Integer value : values) {
                if (value == null || value < 0 || !seen.add(value)) {
                    return List.of();
                }
            }
            return List.copyOf(values);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<String> parseListeningFillBlankPayload(String payload, boolean caseSensitive) {
        if (payload == null || payload.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String value : payload.split(",", -1)) {
            result.add(normalizeGapValue(value, caseSensitive));
        }
        return result;
    }

    private String normalizeGapValue(String value, boolean caseSensitive) {
        if (value == null) {
            return "";
        }
        String spaced = value.trim().replaceAll("\\s+", " ");
        return caseSensitive ? spaced : spaced.toLowerCase(Locale.ROOT);
    }

    private List<String> tokenizeDictation(String value, boolean caseSensitive) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        String text = caseSensitive ? value : value.toLowerCase(Locale.ROOT);
        for (String rawToken : text.split("\\s+")) {
            String token = rawToken.replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", "");
            if (!token.isEmpty()) {
                result.add(token);
            }
        }
        return result;
    }

    /** Reference words found in the answer, each submitted word matching at most one reference word. */
    private int sharedWordCount(List<String> expected, List<String> submitted) {
        Map<String, Integer> available = new HashMap<>();
        submitted.forEach(word -> available.merge(word, 1, Integer::sum));
        int shared = 0;
        for (String word : expected) {
            Integer left = available.get(word);
            if (left != null && left > 0) {
                available.put(word, left - 1);
                shared++;
            }
        }
        return shared;
    }

    private int longestCommonSubsequenceLength(List<String> expected, List<String> submitted) {
        int[] previous = new int[submitted.size() + 1];
        for (String expectedWord : expected) {
            int[] current = new int[submitted.size() + 1];
            for (int j = 1; j <= submitted.size(); j++) {
                if (expectedWord.equals(submitted.get(j - 1))) {
                    current[j] = previous[j - 1] + 1;
                } else {
                    current[j] = Math.max(previous[j], current[j - 1]);
                }
            }
            previous = current;
        }
        return previous[submitted.size()];
    }
}
