package com.pte.attempt.internal.mapper;

import com.pte.attempt.internal.service.cache.ExamItemView;
import com.pte.itembank.TaskRuntimeProfileDescriptor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Encodes the answer key of an exam item as the answer payload a candidate would submit for it, for the
 * demo auto-fill. This is the one student-facing place that deliberately reveals answer keys.
 * Any item without a usable key yields null.
 */
@Component
public class DemoAnswerPayloadBuilder {

    private static final String RENDERER_VERSION_SUFFIX = "_V1";
    private static final String SEPARATOR = ",";

    private final JsonMapper jsonMapper;

    public DemoAnswerPayloadBuilder(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public String build(ExamItemView item) {
        return switch (route(item)) {
            case "MC_READING_SINGLE", "MC_LISTENING_SINGLE", "HIGHLIGHT_CORRECT_SUMMARY", "SELECT_MISSING_WORD" ->
                    singleChoice(item);
            case "MC_READING_MULTIPLE", "MC_LISTENING_MULTIPLE" -> multipleChoice(item);
            case "RE_ORDER_PARAGRAPHS" -> paragraphOrder(item);
            case "FILL_IN_THE_BLANKS_DRAG_AND_DROP", "FILL_IN_THE_BLANKS_DROPDOWN" -> optionGaps(item);
            case "FILL_IN_THE_BLANKS_TYPE_IN" -> typedGaps(item);
            case "HIGHLIGHT_INCORRECT_WORDS" -> wordIndices(item);
            case "WRITE_FROM_DICTATION" -> text(item.correctAnswerText());
            case "SUMMARIZE_WRITTEN_TEXT", "SUMMARIZE_SPOKEN_TEXT", "WRITE_ESSAY" -> text(item.referenceAnswerText());
            default -> null;
        };
    }

    /** Same routing as objective scoring: the frozen runtime contract wins over the task type key. */
    private String route(ExamItemView item) {
        TaskRuntimeProfileDescriptor runtime = item.runtime();
        String route = runtime == null ? item.taskType() : runtime.rendererKey();
        if (route == null) {
            return "";
        }
        return route.endsWith(RENDERER_VERSION_SUFFIX)
                ? route.substring(0, route.length() - RENDERER_VERSION_SUFFIX.length())
                : route;
    }

    private String singleChoice(ExamItemView item) {
        return options(item).stream()
                .filter(FrozenOption::correct)
                .map(option -> String.valueOf(option.orderIndex()))
                .findFirst()
                .orElse(null);
    }

    private String multipleChoice(ExamItemView item) {
        return join(options(item).stream()
                .filter(FrozenOption::correct)
                .map(FrozenOption::orderIndex)
                .sorted()
                .toList());
    }

    /** A paragraph's orderIndex is its correct position, so the answer is all of them ascending. */
    private String paragraphOrder(ExamItemView item) {
        return join(options(item).stream().map(FrozenOption::orderIndex).sorted().toList());
    }

    /** One position per gap, holding the correct option's orderIndex; a gap without a key stays empty. */
    private String optionGaps(ExamItemView item) {
        TreeMap<Integer, Integer> orderIndexByGap = new TreeMap<>();
        for (FrozenOption option : options(item)) {
            Integer gapIndex = option.blankIndex() != null ? option.blankIndex() : option.correctGapIndex();
            if (option.correct() && gapIndex != null) {
                orderIndexByGap.put(gapIndex, option.orderIndex());
            }
        }
        if (orderIndexByGap.isEmpty()) {
            return null;
        }
        int gapCount = orderIndexByGap.lastKey() + 1;
        return IntStream.range(0, gapCount)
                .mapToObj(gap -> orderIndexByGap.containsKey(gap) ? String.valueOf(orderIndexByGap.get(gap)) : "")
                .collect(Collectors.joining(SEPARATOR));
    }

    private String typedGaps(ExamItemView item) {
        List<String> values = readList(item.correctAnswerText(), new TypeReference<List<String>>() {
        });
        boolean unusable = values.stream().anyMatch(value -> value == null || value.contains(SEPARATOR));
        return unusable ? null : join(values);
    }

    private String wordIndices(ExamItemView item) {
        return join(readList(item.correctAnswerText(), new TypeReference<List<Integer>>() {
        }));
    }

    private String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String join(List<?> values) {
        return values.isEmpty() ? null : values.stream().map(String::valueOf).collect(Collectors.joining(SEPARATOR));
    }

    private List<FrozenOption> options(ExamItemView item) {
        return readList(item.optionsJson(), new TypeReference<List<FrozenOption>>() {
        });
    }

    private <T> List<T> readList(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<T> values = jsonMapper.readValue(json, type);
            return values == null ? List.of() : values;
        } catch (JacksonException ex) {
            return List.of();
        }
    }

    /** Authoring's frozen option shape; every field stays declared so unknown-property checks cannot fail. */
    private record FrozenOption(String text, boolean correct, int orderIndex, Integer blankIndex,
            Integer correctGapIndex) {
    }
}
