package com.pte.session.internal.service.draft;

import com.pte.assessment.dto.response.ResolvedExamItemResponse;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.session.internal.dto.response.ExamAnswerKeyResponse;
import com.pte.session.internal.dto.response.ExamItemIssue;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Finds questions that are broken whatever their content says: a missing or contradictory key, gaps that do not
 * match, absent media. Whether a well-formed key is the right answer still takes a person.
 */
@Component
class ExamItemIssueCheck {

    private static final Pattern GAP = Pattern.compile("\\{\\{\\s*\\d*\\s*\\}\\}|_{3,}");
    private static final Pattern POSITION_LIST = Pattern.compile("\\d+(\\s*,\\s*\\d+)+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Set<PteTaskType> SINGLE_ANSWER = EnumSet.of(PteTaskType.MC_READING_SINGLE,
            PteTaskType.MC_LISTENING_SINGLE, PteTaskType.HIGHLIGHT_CORRECT_SUMMARY, PteTaskType.SELECT_MISSING_WORD);

    private final ExamItemAnswerReader answerReader;

    ExamItemIssueCheck(ExamItemAnswerReader answerReader) {
        this.answerReader = answerReader;
    }

    /** In a fixed order; empty for a sound question and for a task type without known rules. */
    List<ExamItemIssue> check(ResolvedExamItemResponse item) {
        PteTaskType type = answerReader.typeOf(item).orElse(null);
        if (type == null) {
            return List.of();
        }
        Set<ExamItemIssue> issues = EnumSet.noneOf(ExamItemIssue.class);
        checkContent(type, item, issues);
        checkKey(type, item, answerReader.read(item), issues);
        return List.copyOf(issues);
    }

    private static void checkContent(PteTaskType type, ResolvedExamItemResponse item, Set<ExamItemIssue> issues) {
        if (type.requiresPromptText() && isBlank(item.promptText())) {
            issues.add(ExamItemIssue.MISSING_PROMPT);
        }
        if (type.requiresAudioPrompt() && item.audioPromptRef() == null) {
            issues.add(ExamItemIssue.MISSING_AUDIO);
        }
        if (type.requiresImagePrompt() && item.imagePromptRef() == null) {
            issues.add(ExamItemIssue.MISSING_IMAGE);
        }
        if (type.requiresReferenceAnswer() && isBlank(item.referenceAnswerText())) {
            issues.add(ExamItemIssue.MISSING_REFERENCE);
        }
    }

    private static void checkKey(PteTaskType type, ResolvedExamItemResponse item, ExamAnswerKeyResponse.Item key,
            Set<ExamItemIssue> issues) {
        switch (type) {
            case FILL_IN_THE_BLANKS_DROPDOWN, FILL_IN_THE_BLANKS_DRAG_AND_DROP -> checkOptionGaps(type, item, key, issues);
            case FILL_IN_THE_BLANKS_TYPE_IN -> checkTypedGaps(item, key, issues);
            case HIGHLIGHT_INCORRECT_WORDS -> checkWordPositions(item, key, issues);
            case RE_ORDER_PARAGRAPHS -> {
                checkOptions(type, key.options(), issues);
                if (contradictsPositions(item.correctAnswerText())) {
                    issues.add(ExamItemIssue.KEY_CONFLICT);
                }
            }
            default -> {
                if (type.requiresOptions()) {
                    checkOptions(type, key.options(), issues);
                } else if (type.requiresCorrectAnswer() && key.correctAnswers().isEmpty()) {
                    issues.add(ExamItemIssue.NO_ANSWER);
                }
            }
        }
    }

    private static void checkOptions(PteTaskType type, List<ExamAnswerKeyResponse.Option> options,
            Set<ExamItemIssue> issues) {
        long correct = options.stream().filter(ExamAnswerKeyResponse.Option::correct).count();
        // A paragraph's position is its key, so re-order questions carry no correct flag.
        if (options.isEmpty() || (type.requiresCorrectAnswer() && correct == 0)) {
            issues.add(ExamItemIssue.NO_ANSWER);
        }
        if (SINGLE_ANSWER.contains(type) && correct > 1) {
            issues.add(ExamItemIssue.MULTIPLE_ANSWERS);
        }
        if (hasDuplicates(options)) {
            issues.add(ExamItemIssue.DUPLICATE_OPTIONS);
        }
    }

    private static void checkOptionGaps(PteTaskType type, ResolvedExamItemResponse item,
            ExamAnswerKeyResponse.Item key, Set<ExamItemIssue> issues) {
        Map<Integer, Long> keysPerGap = key.options().stream()
                .filter(option -> option.correct() && option.gapIndex() != null)
                .collect(Collectors.groupingBy(ExamAnswerKeyResponse.Option::gapIndex, Collectors.counting()));
        if (keysPerGap.isEmpty()) {
            issues.add(ExamItemIssue.NO_ANSWER);
            return;
        }
        Set<Integer> expected = IntStream.range(0, gapCount(item.promptText())).boxed()
                .collect(Collectors.toCollection(TreeSet::new));
        if (!expected.equals(keysPerGap.keySet())) {
            issues.add(ExamItemIssue.GAP_MISMATCH);
        }
        if (keysPerGap.values().stream().anyMatch(count -> count > 1)) {
            issues.add(ExamItemIssue.MULTIPLE_ANSWERS);
        }
        // Each dropdown has its own list, while a word bank may hold the same word for two gaps.
        if (type == PteTaskType.FILL_IN_THE_BLANKS_DROPDOWN && key.options().stream()
                .filter(option -> option.gapIndex() != null)
                .collect(Collectors.groupingBy(ExamAnswerKeyResponse.Option::gapIndex))
                .values().stream().anyMatch(ExamItemIssueCheck::hasDuplicates)) {
            issues.add(ExamItemIssue.DUPLICATE_OPTIONS);
        }
    }

    private static void checkTypedGaps(ResolvedExamItemResponse item, ExamAnswerKeyResponse.Item key,
            Set<ExamItemIssue> issues) {
        if (key.correctAnswers().isEmpty()) {
            issues.add(isBlank(item.correctAnswerText()) ? ExamItemIssue.NO_ANSWER : ExamItemIssue.INVALID_ANSWER);
            return;
        }
        // The submitted gaps travel comma-joined, so a key with a comma could never be matched.
        if (key.correctAnswers().stream().anyMatch(answer -> answer.isBlank() || answer.contains(","))) {
            issues.add(ExamItemIssue.INVALID_ANSWER);
        }
        if (key.correctAnswers().size() != gapCount(item.promptText())) {
            issues.add(ExamItemIssue.GAP_MISMATCH);
        }
    }

    private static void checkWordPositions(ResolvedExamItemResponse item, ExamAnswerKeyResponse.Item key,
            Set<ExamItemIssue> issues) {
        List<Integer> positions = key.wordPositions();
        if (positions.isEmpty()) {
            issues.add(isBlank(item.correctAnswerText()) ? ExamItemIssue.NO_ANSWER : ExamItemIssue.INVALID_ANSWER);
            return;
        }
        int words = isBlank(item.promptText()) ? 0 : WHITESPACE.split(item.promptText().trim()).length;
        if (positions.stream().anyMatch(position -> position < 0 || position >= words)
                || new HashSet<>(positions).size() != positions.size()) {
            issues.add(ExamItemIssue.INVALID_ANSWER);
        }
    }

    /**
     * The scorer takes each paragraph's position as its rank, so a written list of ranks can only agree with it when
     * it ascends. A key in any other form says nothing about the order.
     */
    private static boolean contradictsPositions(String key) {
        if (isBlank(key) || !POSITION_LIST.matcher(key.trim()).matches()) {
            return false;
        }
        List<Integer> ranks = Pattern.compile(",").splitAsStream(key).map(String::trim).map(Integer::valueOf).toList();
        return !ranks.equals(ranks.stream().sorted().toList());
    }

    private static boolean hasDuplicates(List<ExamAnswerKeyResponse.Option> options) {
        List<String> texts = options.stream().map(ExamAnswerKeyResponse.Option::text).filter(Objects::nonNull)
                .map(text -> WHITESPACE.matcher(text.trim()).replaceAll(" ").toLowerCase(Locale.ROOT)).toList();
        return new HashSet<>(texts).size() != texts.size();
    }

    private static int gapCount(String prompt) {
        return prompt == null ? 0 : (int) GAP.matcher(prompt).results().count();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
