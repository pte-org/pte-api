package com.pte.session.internal.service.draft;

import com.pte.assessment.dto.response.ResolvedExamItemResponse;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.session.internal.dto.response.ExamAnswerKeyResponse;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Turns the answer fields frozen in an exam item into a key a person can read. */
@Component
class ExamItemAnswerReader {

    private static final String RENDERER_VERSION_SUFFIX = "_V1";
    private static final String SHORT_ANSWER_SEPARATOR = "/";

    private final JsonMapper jsonMapper;

    ExamItemAnswerReader(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    ExamAnswerKeyResponse.Item read(ResolvedExamItemResponse item) {
        PteTaskType type = typeOf(item).orElse(null);
        String key = item.correctAnswerText();
        // The scorer reads only the options of a question that has them; a typed key kept beside them is a note.
        boolean typedKey = type == null || !(type.requiresOptions() || type == PteTaskType.HIGHLIGHT_INCORRECT_WORDS);
        List<String> answers = typedKey ? answers(type, key) : List.of();
        List<Integer> positions = type == PteTaskType.HIGHLIGHT_INCORRECT_WORDS
                ? list(key, new TypeReference<List<Integer>>() { }) : List.of();
        return new ExamAnswerKeyResponse.Item(item.snapshotItemPublicId(), options(item.optionsJson()), answers,
                positions, blankToNull(item.referenceAnswerText()));
    }

    /** The frozen runtime contract wins over the task type, as in scoring; empty for a type of another kind. */
    Optional<PteTaskType> typeOf(ResolvedExamItemResponse item) {
        String renderer = item.runtime() == null ? null : item.runtime().rendererKey();
        String route = renderer == null ? item.taskType() : renderer;
        if (route == null) {
            return Optional.empty();
        }
        String name = route.endsWith(RENDERER_VERSION_SUFFIX)
                ? route.substring(0, route.length() - RENDERER_VERSION_SUFFIX.length()) : route;
        return Arrays.stream(PteTaskType.values()).filter(type -> type.name().equals(name)).findFirst();
    }

    private List<String> answers(PteTaskType type, String key) {
        if (key == null || key.isBlank()) {
            return List.of();
        }
        if (type == PteTaskType.FILL_IN_THE_BLANKS_TYPE_IN) {
            return list(key, new TypeReference<List<String>>() { });
        }
        if (type == PteTaskType.ANSWER_SHORT_QUESTION) {
            return Arrays.stream(key.split(SHORT_ANSWER_SEPARATOR)).map(String::trim)
                    .filter(answer -> !answer.isEmpty()).toList();
        }
        return List.of(key.trim());
    }

    private List<ExamAnswerKeyResponse.Option> options(String json) {
        return list(json, new TypeReference<List<FrozenOption>>() { }).stream()
                .map(option -> new ExamAnswerKeyResponse.Option(option.orderIndex(), option.text(), option.correct(),
                        option.blankIndex() != null ? option.blankIndex() : option.correctGapIndex()))
                .sorted(Comparator.comparingInt(ExamAnswerKeyResponse.Option::orderIndex))
                .toList();
    }

    /** Empty when the text is missing or is not the list expected; the issue check then reports the question. */
    private <T> List<T> list(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<T> values = jsonMapper.readValue(json, type);
            return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
        } catch (JacksonException ex) {
            return List.of();
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Authoring's frozen option shape. */
    private record FrozenOption(String text, boolean correct, int orderIndex, Integer blankIndex,
            Integer correctGapIndex) {
    }
}
