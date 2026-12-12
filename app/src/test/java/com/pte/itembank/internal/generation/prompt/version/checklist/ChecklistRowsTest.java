package com.pte.itembank.internal.generation.prompt.version.checklist;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.exception.AiPromptException;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow;
import com.pte.itembank.internal.generation.review.ReviewChecklist;
import com.pte.itembank.internal.generation.review.ReviewPromptDefaults;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChecklistRowsTest {

    private final PromptContent shipped = ReviewPromptDefaults.content();

    @ParameterizedTest
    @CsvSource({
            "Độ dài câu, doDaiCau",
            "Ocean topic, oceanTopic",
            "'  Red   UMBRELLA!! ', redUmbrella",
            "Hihi, hihi",
            "123, criterion",
            "!!!, criterion",
            "Verdict, verdict2",
            "checks, checks2",
    })
    void aKeyIsMadeFromTheName(String name, String key) {
        assertThat(ChecklistKeys.newKey(name, Set.of())).isEqualTo(key);
    }

    @Test
    void aLongNameIsCutAndACollisionAfterCuttingGetsASuffixWithinTheLimit() {
        String name = "a very long criterion name that goes well past the forty character limit";
        String first = ChecklistKeys.newKey(name, Set.of());

        String second = ChecklistKeys.newKey(name, Set.of(first));

        assertThat(first).hasSize(ChecklistKeys.MAX_LENGTH);
        assertThat(second).hasSizeLessThanOrEqualTo(ChecklistKeys.MAX_LENGTH).endsWith("2").isNotEqualTo(first);
    }

    @Test
    void theShippedChecklistIsSixBuiltInRowsAndRoundTripsUnchanged() {
        List<PromptChecklistRow> rows = ChecklistRows.rows(shipped);

        assertThat(rows).hasSize(6).allMatch(PromptChecklistRow::builtIn)
                .allSatisfy(row -> assertThat(row.rowId()).startsWith("row-").doesNotContain(row.name()));
        assertThat(ChecklistRows.applyRows(shipped, shipped, rows)).isEqualTo(shipped);
    }

    @Test
    void aNewRowGetsAKeyTheReviewerParserReadsAndRewordingKeepsTheKey() {
        List<PromptChecklistRow> rows = new ArrayList<>(ChecklistRows.rows(shipped));
        PromptChecklistRow clarity = rows.get(4);
        rows.set(4, new PromptChecklistRow(clarity.rowId(), "Wording", "Is it easy to read?", true));
        rows.add(new PromptChecklistRow(null, "Độ dài câu", "Is every sentence under twenty words?", false));

        PromptContent saved = ChecklistRows.applyRows(shipped, shipped, rows);

        assertThat(ReviewChecklist.keys(saved)).contains("clarity", "doDaiCau").doesNotContain("wording");
        assertThat(ChecklistRows.rows(saved)).extracting(PromptChecklistRow::name).contains("Wording", "Độ dài câu");
    }

    @Test
    void aBuiltInCriterionCanBeRemoved() {
        List<PromptChecklistRow> rows = new ArrayList<>(ChecklistRows.rows(shipped));
        rows.remove(1); // CEFR fit

        PromptContent saved = ChecklistRows.applyRows(shipped, shipped, rows);

        assertThat(ReviewChecklist.keys(saved)).doesNotContain("cefrFit").hasSize(5);
    }

    @Test
    void removingEveryCriterionLeavesASectionWithNoCriteriaSoNothingIsReviewed() {
        PromptContent saved = ChecklistRows.applyRows(shipped, shipped, List.of());

        assertThat(saved.sections()).anyMatch(section -> ChecklistRows.SECTION_ID.equals(section.id()));
        assertThat(ChecklistRows.rows(saved)).isEmpty();
        assertThat(ReviewChecklist.keys(saved)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"'Bad (name)', Q", "'Bad: name', Q", "'', Q", "Name, ''"})
    void aRowWithAnUnusableNameOrNoQuestionIsRefused(String name, String question) {
        List<PromptChecklistRow> rows = new ArrayList<>(ChecklistRows.rows(shipped));
        rows.add(new PromptChecklistRow(null, name, question, false));

        assertThatThrownBy(() -> ChecklistRows.applyRows(shipped, shipped, rows)).isInstanceOf(AiPromptException.class);
    }

    @Test
    void aLegacyLineInAnotherFormIsSavedInTheKeyedFormUnderTheKeyTheReviewerAlreadyUses() {
        PromptContent legacy = new PromptContent("Reviewer", List.of(), List.of(new PromptContent.Section(
                ChecklistRows.SECTION_ID, "Your Review Checklist", List.of(Block.list("", List.of(
                        "Clarity (clarity): Is it clear?", "Hihi"))))));

        PromptContent saved = ChecklistRows.applyRows(legacy, legacy, ChecklistRows.rows(legacy));

        assertThat(saved.sections().get(0).blocks().get(0).items()).containsExactly("Clarity (clarity): Is it clear?",
                "Hihi (hihi): Hihi");
        assertThat(ReviewChecklist.keys(saved)).isEqualTo(ReviewChecklist.keys(legacy));
    }

    @Test
    void aLineWrittenWithoutAKeyIsARowThatCanBeRemoved() {
        PromptContent stored = new PromptContent("Reviewer", List.of(), List.of(new PromptContent.Section(
                ChecklistRows.SECTION_ID, "Checklist", List.of(Block.list("", List.of(
                        "Clarity (clarity): Is it clear?", "Hihi", "Haha"))))));

        List<PromptChecklistRow> rows = ChecklistRows.rows(stored);

        assertThat(rows).extracting(PromptChecklistRow::name).containsExactly("Clarity", "Hihi", "Haha");
        assertThat(ReviewChecklist.keys(ChecklistRows.applyRows(stored, stored, List.of()))).isEmpty();
        assertThat(ReviewChecklist.keys(ChecklistRows.applyRows(stored, stored, rows.subList(1, 2))))
                .containsExactly("hihi");
    }
}
