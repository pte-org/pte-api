package com.pte.scoring.internal.service.objective;

import com.pte.attempt.dto.response.SubmittedAnswerView;
import com.pte.scoring.internal.constant.ObjectiveRuleConstants;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Scores option-based objective answers against the frozen option set (choice, re-order, fill-blanks). */
class OptionAnswerScorer {

    private static final int FULL = ObjectiveRuleConstants.FULL_SCORE;

    private final JsonMapper jsonMapper;

    OptionAnswerScorer(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /** The policy's right or wrong score; no answer at all is 0 whatever the policy (as exam ingest scores it). */
    int scoreSingleChoice(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        Integer correctOrderIndex = parseOptions(answer.optionsJson()).stream()
                .filter(FrozenOption::correct)
                .map(FrozenOption::orderIndex)
                .findFirst()
                .orElse(null);
        Integer submittedOrderIndex = OrderIndexPayload.parsePayloadAsOrderIndex(answer.payload());
        if (submittedOrderIndex == null) {
            return 0;
        }
        return correctOrderIndex != null && correctOrderIndex.equals(submittedOrderIndex)
                ? policy.rightScore() : policy.wrongScore();
    }

    /**
     * Selections against the correct options, scored by the policy ({@link ObjectiveRulePolicy#choices}); the
     * default is PTE negative marking: +1 per correct selection, -1 per incorrect one, floored at 0, on the 0-100
     * scale relative to the number of correct options.
     */
    int scoreMultipleChoice(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        Set<Integer> correctIndexes = parseOptions(answer.optionsJson()).stream()
                .filter(FrozenOption::correct)
                .map(FrozenOption::orderIndex)
                .collect(java.util.stream.Collectors.toSet());
        if (correctIndexes.isEmpty()) {
            return 0;
        }
        Set<Integer> submitted = OrderIndexPayload.parsePayloadAsOrderIndexSet(answer.payload());
        int correctSelections = 0;
        int incorrectSelections = 0;
        for (Integer selected : submitted) {
            if (correctIndexes.contains(selected)) {
                correctSelections++;
            } else {
                incorrectSelections++;
            }
        }
        return policy.choices(correctSelections, incorrectSelections, correctIndexes.size());
    }

    /**
     * Paragraph order by the policy's unit. {@code orderIndex} is each paragraph's correct position, so a pair at
     * submitted positions (i, i+1) is right exactly when {@code submitted[i+1] == submitted[i] + 1} (ADJACENT_PAIRS,
     * the default), and a paragraph is in its place when {@code submitted[i] == i} (POSITIONS).
     */
    int scoreReorderParagraphs(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        int totalParagraphs = parseOptions(answer.optionsJson()).size();
        if (totalParagraphs == 0) {
            return 0;
        }
        if (totalParagraphs == 1) {
            List<Integer> submitted = OrderIndexPayload.parsePayloadAsOrderIndexList(answer.payload());
            return submitted.size() == 1 && submitted.get(0) != null ? FULL : 0;
        }
        List<Integer> submitted = OrderIndexPayload.parsePayloadAsOrderIndexList(answer.payload());
        if (policy.orderUnit() != ObjectiveRulePolicy.OrderUnit.ADJACENT_PAIRS) {
            int inPlace = paragraphsInPlace(submitted);
            return policy.orderUnit() == ObjectiveRulePolicy.OrderUnit.POSITIONS
                    ? Math.round((float) FULL * inPlace / totalParagraphs) : (inPlace == totalParagraphs ? FULL : 0);
        }
        int totalPairs = totalParagraphs - 1;
        int correctPairs = 0;
        for (int i = 0; i < submitted.size() - 1; i++) {
            Integer current = submitted.get(i);
            Integer next = submitted.get(i + 1);
            if (current != null && next != null && next == current + 1) {
                correctPairs++;
            }
        }
        return Math.round((float) FULL * correctPairs / totalPairs);
    }

    private static int paragraphsInPlace(List<Integer> submitted) {
        int inPlace = 0;
        for (int position = 0; position < submitted.size(); position++) {
            Integer paragraph = submitted.get(position);
            if (paragraph != null && paragraph == position) {
                inPlace++;
            }
        }
        return inPlace;
    }

    /**
     * Shared evaluator for both fill-blanks types: {@code FILL_IN_THE_BLANKS_DRAG_AND_DROP}
     * (shared word bank — each correct option's target gap comes from {@link
     * FrozenOption#correctGapIndex}) and {@code FILL_IN_THE_BLANKS_DROPDOWN}
     * (per-blank groups — each correct option's target gap comes from {@link
     * FrozenOption#blankIndex}, since every option in a group already carries
     * it). Payload parsing preserves a trailing empty entry (mirrors the
     * frontend's positional convention).
     */
    int scoreFillBlanks(SubmittedAnswerView answer, ObjectiveRulePolicy policy) {
        Map<Integer, Integer> correctOrderIndexByGap = correctOrderIndexByGap(parseOptions(answer.optionsJson()));
        if (correctOrderIndexByGap.isEmpty()) {
            return 0;
        }
        List<Integer> submitted = OrderIndexPayload.parsePayloadAsOrderIndexList(answer.payload());
        int correctGaps = 0;
        for (Map.Entry<Integer, Integer> entry : correctOrderIndexByGap.entrySet()) {
            int gapIndex = entry.getKey();
            Integer submittedOrderIndex = gapIndex < submitted.size() ? submitted.get(gapIndex) : null;
            if (submittedOrderIndex != null && submittedOrderIndex.equals(entry.getValue())) {
                correctGaps++;
            }
        }
        return policy.share(correctGaps, correctOrderIndexByGap.size());
    }

    /** gapIndex -> the correct option's orderIndex for that gap, ascending by gap. */
    private Map<Integer, Integer> correctOrderIndexByGap(List<FrozenOption> options) {
        Map<Integer, Integer> result = new TreeMap<>();
        for (FrozenOption option : options) {
            if (!option.correct()) {
                continue;
            }
            Integer gapIndex = option.blankIndex() != null ? option.blankIndex() : option.correctGapIndex();
            if (gapIndex != null) {
                result.put(gapIndex, option.orderIndex());
            }
        }
        return result;
    }

    private List<FrozenOption> parseOptions(String optionsJson) {
        if (optionsJson == null || optionsJson.isBlank()) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(optionsJson, new TypeReference<List<FrozenOption>>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    /**
     * Mirrors authoring's frozen option shape (text/correct/orderIndex/
     * blankIndex/correctGapIndex).
     */
    private record FrozenOption(String text, boolean correct, int orderIndex, Integer blankIndex, Integer correctGapIndex) {
    }
}
