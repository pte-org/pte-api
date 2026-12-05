package com.pte.billing.internal.service;

import com.pte.billing.domain.ApplicationQuestion;
import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import com.pte.billing.internal.dto.ApplicationQuestionOption;
import com.pte.billing.internal.dto.request.application.ApplicationAnswerRequest;
import com.pte.billing.internal.dto.response.ApplicationAnswerResponse;
import com.pte.billing.internal.exception.application.ApplicationAnswerInvalidException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationAnswerServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T03:00:00Z"), ZoneOffset.UTC);

    @Mock
    private ApplicationQuestionService questionService;

    private ApplicationAnswerService service;

    @BeforeEach
    void setUp() {
        service = new ApplicationAnswerService(questionService, JsonMapper.builder().build(), CLOCK);
    }

    private static ApplicationQuestion question(ApplicationQuestionType type, boolean required) {
        ApplicationQuestion question = new ApplicationQuestion();
        question.setPublicId(UUID.randomUUID());
        question.setPromptVi("Câu hỏi " + type);
        question.setPromptEn("Question " + type);
        question.setQuestionType(type);
        question.setRequired(required);
        return question;
    }

    private void active(ApplicationQuestion... questions) {
        when(questionService.activeQuestions()).thenReturn(List.of(questions));
    }

    private static ApplicationAnswerRequest answer(ApplicationQuestion question, String value) {
        return new ApplicationAnswerRequest(question.getPublicId(), value);
    }

    private void assertRejected(ApplicationQuestion question, String value, String reason) {
        assertThatThrownBy(() -> service.snapshot(List.of(answer(question, value))))
                .isInstanceOfSatisfying(ApplicationAnswerInvalidException.class, error -> {
                    assertThat(error.getCode()).isEqualTo(ApplicationQuestionConstants.APPLICATION_ANSWER_INVALID);
                    assertThat(error.getData()).isEqualTo(Map.of(
                            ApplicationQuestionConstants.ANSWER_FIELD_QUESTION_ID, question.getPublicId().toString(),
                            ApplicationQuestionConstants.ANSWER_FIELD_REASON, reason));
                });
    }

    @Test
    @DisplayName("with no active question there is nothing to store")
    void noQuestions() {
        when(questionService.activeQuestions()).thenReturn(List.of());

        assertThat(service.snapshot(null)).isNull();
        assertThat(service.snapshot(List.of())).isNull();
    }

    @Test
    @DisplayName("the snapshot keeps both prompts and the trimmed answer, in question order")
    void snapshotShape() {
        ApplicationQuestion first = question(ApplicationQuestionType.TEXT, true);
        ApplicationQuestion second = question(ApplicationQuestionType.URL, false);
        active(first, second);

        String json = service.snapshot(List.of(answer(first, "  Trung tâm luyện thi  ")));
        List<ApplicationAnswerResponse> parsed = service.parse(json);

        assertThat(parsed).hasSize(2);
        assertThat(parsed.get(0).questionId()).isEqualTo(first.getPublicId());
        assertThat(parsed.get(0).promptVi()).isEqualTo("Câu hỏi TEXT");
        assertThat(parsed.get(0).promptEn()).isEqualTo("Question TEXT");
        assertThat(parsed.get(0).answer()).isEqualTo("Trung tâm luyện thi");
        assertThat(parsed.get(0).required()).isTrue();
        assertThat(parsed.get(1).answer()).isNull();
    }

    @Test
    @DisplayName("a required question without an answer is refused, a blank answer counts as none")
    void requiredMissing() {
        ApplicationQuestion required = question(ApplicationQuestionType.TEXT, true);
        active(required);

        assertRejected(required, "   ", ApplicationQuestionConstants.ANSWER_REASON_REQUIRED);
        assertThatThrownBy(() -> service.snapshot(List.of()))
                .isInstanceOf(ApplicationAnswerInvalidException.class);
    }

    @Test
    @DisplayName("an optional question may be skipped")
    void optionalSkipped() {
        ApplicationQuestion optional = question(ApplicationQuestionType.TEXT, false);
        active(optional);

        assertThat(service.parse(service.snapshot(List.of()))).singleElement()
                .satisfies(item -> assertThat(item.answer()).isNull());
    }

    @Test
    @DisplayName("an answer to a question that is not active is refused")
    void unknownQuestion() {
        ApplicationQuestion known = question(ApplicationQuestionType.TEXT, false);
        ApplicationQuestion stranger = question(ApplicationQuestionType.TEXT, false);
        active(known);

        assertRejected(stranger, "x", ApplicationQuestionConstants.ANSWER_REASON_UNKNOWN_QUESTION);
    }

    @Test
    @DisplayName("text is limited to 500 characters and long text to 2000")
    void textLengths() {
        ApplicationQuestion text = question(ApplicationQuestionType.TEXT, false);
        ApplicationQuestion longText = question(ApplicationQuestionType.LONG_TEXT, false);
        active(text);
        assertRejected(text, "a".repeat(501), ApplicationQuestionConstants.ANSWER_REASON_TOO_LONG);
        assertThat(service.snapshot(List.of(answer(text, "a".repeat(500))))).isNotNull();

        active(longText);
        assertThat(service.snapshot(List.of(answer(longText, "a".repeat(2000))))).isNotNull();
        assertRejected(longText, "a".repeat(2001), ApplicationQuestionConstants.ANSWER_REASON_TOO_LONG);
    }

    @Test
    @DisplayName("a number must be a whole number inside the question's bounds")
    void numbers() {
        ApplicationQuestion number = question(ApplicationQuestionType.NUMBER, true);
        number.setMinValue(0);
        number.setMaxValue(1000);
        active(number);

        assertThat(service.snapshot(List.of(answer(number, "250")))).isNotNull();
        assertThat(service.snapshot(List.of(answer(number, "0")))).isNotNull();
        assertThat(service.snapshot(List.of(answer(number, "1000")))).isNotNull();
        assertRejected(number, "abc", ApplicationQuestionConstants.ANSWER_REASON_NOT_A_NUMBER);
        assertRejected(number, "12.5", ApplicationQuestionConstants.ANSWER_REASON_NOT_A_NUMBER);
        assertRejected(number, "1e3", ApplicationQuestionConstants.ANSWER_REASON_NOT_A_NUMBER);
        assertRejected(number, "99999999999999999999", ApplicationQuestionConstants.ANSWER_REASON_NOT_A_NUMBER);
        assertRejected(number, "-1", ApplicationQuestionConstants.ANSWER_REASON_OUT_OF_RANGE);
        assertRejected(number, "1001", ApplicationQuestionConstants.ANSWER_REASON_OUT_OF_RANGE);
    }

    @Test
    @DisplayName("a number question without bounds accepts any whole number")
    void numbersUnbounded() {
        ApplicationQuestion number = question(ApplicationQuestionType.NUMBER, true);
        active(number);

        assertThat(service.snapshot(List.of(answer(number, "-5")))).isNotNull();
    }

    @Test
    @DisplayName("a year runs from 1900 to the current year")
    void years() {
        ApplicationQuestion year = question(ApplicationQuestionType.YEAR, true);
        active(year);

        assertThat(service.snapshot(List.of(answer(year, "1900")))).isNotNull();
        assertThat(service.snapshot(List.of(answer(year, "2015")))).isNotNull();
        assertThat(service.snapshot(List.of(answer(year, "2026")))).isNotNull();
        assertRejected(year, "1899", ApplicationQuestionConstants.ANSWER_REASON_INVALID_YEAR);
        assertRejected(year, "2027", ApplicationQuestionConstants.ANSWER_REASON_INVALID_YEAR);
        assertRejected(year, "hai nghìn", ApplicationQuestionConstants.ANSWER_REASON_INVALID_YEAR);
    }

    @Test
    @DisplayName("a link must be an http or https address with a host")
    void urls() {
        ApplicationQuestion url = question(ApplicationQuestionType.URL, true);
        active(url);

        assertThat(service.snapshot(List.of(answer(url, "https://example.edu.vn/trang-chu")))).isNotNull();
        assertThat(service.snapshot(List.of(answer(url, "HTTP://example.com")))).isNotNull();
        assertRejected(url, "example.com", ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        assertRejected(url, "ftp://example.com", ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        assertRejected(url, "javascript:alert(1)", ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        assertRejected(url, "https://", ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        assertRejected(url, "https://localhost", ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        assertRejected(url, "https://exa mple.com", ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
        assertRejected(url, "https://example.com/" + "a".repeat(500), ApplicationQuestionConstants.ANSWER_REASON_INVALID_URL);
    }

    private static final ApplicationQuestionOption SMALL = new ApplicationQuestionOption("small", "Nhỏ", "Small");
    private static final ApplicationQuestionOption LARGE = new ApplicationQuestionOption("large", "Lớn", "Large");

    private ApplicationQuestion choiceQuestion(boolean required) {
        ApplicationQuestion question = question(ApplicationQuestionType.SINGLE_CHOICE, required);
        lenient().when(questionService.optionsOf(question)).thenReturn(List.of(SMALL, LARGE));
        return question;
    }

    @Test
    @DisplayName("a chosen option is stored by value together with its labels as they are now")
    void choice_stored() {
        ApplicationQuestion question = choiceQuestion(true);
        active(question);

        List<ApplicationAnswerResponse> parsed = service.parse(service.snapshot(List.of(answer(question, " large "))));

        assertThat(parsed).singleElement().satisfies(item -> {
            assertThat(item.answer()).isEqualTo("large");
            assertThat(item.answerLabelVi()).isEqualTo("Lớn");
            assertThat(item.answerLabelEn()).isEqualTo("Large");
            assertThat(item.questionType()).isEqualTo(ApplicationQuestionType.SINGLE_CHOICE);
        });
    }

    @Test
    @DisplayName("a value that is not one of the options is refused, whatever it looks like")
    void choice_notAnOption() {
        ApplicationQuestion question = choiceQuestion(true);
        active(question);

        assertRejected(question, "huge", ApplicationQuestionConstants.ANSWER_REASON_INVALID_CHOICE);
        assertRejected(question, "Lớn", ApplicationQuestionConstants.ANSWER_REASON_INVALID_CHOICE);
        assertRejected(question, "LARGE", ApplicationQuestionConstants.ANSWER_REASON_INVALID_CHOICE);
    }

    @Test
    @DisplayName("a required choice must be picked, an optional one may be skipped")
    void choice_requiredAndOptional() {
        ApplicationQuestion required = choiceQuestion(true);
        active(required);
        assertRejected(required, "", ApplicationQuestionConstants.ANSWER_REASON_REQUIRED);

        ApplicationQuestion optional = choiceQuestion(false);
        active(optional);
        assertThat(service.parse(service.snapshot(List.of()))).singleElement()
                .satisfies(item -> {
                    assertThat(item.answer()).isNull();
                    assertThat(item.answerLabelVi()).isNull();
                });
    }

    @Test
    @DisplayName("a question with no readable options accepts no answer")
    void choice_withoutOptions() {
        ApplicationQuestion question = question(ApplicationQuestionType.SINGLE_CHOICE, true);
        active(question);

        assertRejected(question, "small", ApplicationQuestionConstants.ANSWER_REASON_INVALID_CHOICE);
    }

    @Test
    @DisplayName("the year follows Vietnam's calendar, which is ahead of UTC")
    void yearInVietnamTime() {
        // 20:00 UTC on 31 December is already 1 January in Vietnam.
        Clock newYearInVietnam = Clock.fixed(Instant.parse("2026-12-31T20:00:00Z"), ZoneOffset.UTC);
        ApplicationAnswerService vietnam =
                new ApplicationAnswerService(questionService, JsonMapper.builder().build(), newYearInVietnam);
        ApplicationQuestion year = question(ApplicationQuestionType.YEAR, true);
        active(year);

        assertThat(vietnam.snapshot(List.of(answer(year, "2027")))).isNotNull();
        assertThatThrownBy(() -> vietnam.snapshot(List.of(answer(year, "2028"))))
                .isInstanceOf(ApplicationAnswerInvalidException.class);
    }

    @Test
    @DisplayName("what is stored keeps reading when a later version adds fields")
    void unknownStoredFieldsAreIgnored() {
        String json = "[{\"questionId\":\"" + UUID.randomUUID() + "\",\"promptVi\":\"vi\",\"promptEn\":\"en\","
                + "\"questionType\":\"TEXT\",\"required\":true,\"answer\":\"ok\",\"addedLater\":42}]";

        assertThat(service.parse(json)).singleElement().satisfies(item -> {
            assertThat(item.answer()).isEqualTo("ok");
            assertThat(item.promptEn()).isEqualTo("en");
        });
    }

    @Test
    @DisplayName("an unreadable stored snapshot reads as having none instead of failing")
    void unreadableSnapshot() {
        assertThat(service.parse("{not json")).isEmpty();
        assertThat(service.parse("[{\"questionType\":\"NOT_A_TYPE\"}]")).isEmpty();
    }

    @Test
    @DisplayName("an application stored before answers existed reads as having none")
    void parseNothing() {
        assertThat(service.parse(null)).isEmpty();
        assertThat(service.parse("  ")).isEmpty();
    }
}
