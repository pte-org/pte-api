package com.pte.billing.internal.service;

import com.pte.billing.domain.ApplicationQuestion;
import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import com.pte.billing.internal.dto.ApplicationQuestionOption;
import com.pte.billing.internal.dto.request.application.ApplicationQuestionMoveRequest.Direction;
import com.pte.billing.internal.dto.request.application.ApplicationQuestionRequest;
import com.pte.billing.internal.dto.response.ApplicationQuestionResponse;
import com.pte.billing.internal.exception.application.ApplicationQuestionInvalidException;
import com.pte.billing.internal.exception.application.ApplicationQuestionLimitException;
import com.pte.billing.internal.exception.application.ApplicationQuestionNotFoundException;
import com.pte.billing.internal.repository.ApplicationQuestionRepository;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationQuestionServiceTest {

    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));

    @Mock
    private ApplicationQuestionRepository repository;
    @Mock
    private AuditLogService auditLogService;

    private ApplicationQuestionService service;

    @BeforeEach
    void setUp() {
        service = new ApplicationQuestionService(repository, auditLogService, JsonMapper.builder().build());
    }

    private static ApplicationQuestionRequest request(ApplicationQuestionType type, Integer min, Integer max,
            boolean active) {
        return new ApplicationQuestionRequest("  Câu hỏi  ", " Question ", type, min, max, true, active, null);
    }

    private static ApplicationQuestion question(int sortOrder, boolean active) {
        ApplicationQuestion question = new ApplicationQuestion();
        question.setPublicId(UUID.randomUUID());
        question.setPromptVi("vi " + sortOrder);
        question.setPromptEn("en " + sortOrder);
        question.setSortOrder(sortOrder);
        question.setActive(active);
        return question;
    }

    private static List<ApplicationQuestion> activeQuestions(int count) {
        List<ApplicationQuestion> questions = new ArrayList<>();
        for (int position = 1; position <= count; position++) {
            questions.add(question(position, true));
        }
        return questions;
    }

    @Test
    @DisplayName("create trims both prompts, appends after the last question and audits")
    void create_appendsAndTrims() {
        when(repository.lockAllLive()).thenReturn(List.of(question(1, true), question(4, true)));
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        ApplicationQuestionResponse created = service.create(request(ApplicationQuestionType.TEXT, null, null, true), ADMIN);

        assertThat(created.promptVi()).isEqualTo("Câu hỏi");
        assertThat(created.promptEn()).isEqualTo("Question");
        assertThat(created.sortOrder()).isEqualTo(5);
        verify(auditLogService).record(eq(ADMIN), eq(ApplicationQuestionConstants.APPLICATION_QUESTION_AGGREGATE), any(),
                eq(ApplicationQuestionConstants.AUDIT_APPLICATION_QUESTION_CREATE), any());
    }

    @Test
    @DisplayName("an active question is refused once ten are already active")
    void create_activeLimit() {
        when(repository.lockAllLive()).thenReturn(activeQuestions(ApplicationQuestionConstants.MAX_ACTIVE_APPLICATION_QUESTIONS));

        assertThatThrownBy(() -> service.create(request(ApplicationQuestionType.TEXT, null, null, true), ADMIN))
                .isInstanceOf(ApplicationQuestionLimitException.class);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("an inactive question can be created even when ten are active")
    void create_inactiveIgnoresLimit() {
        when(repository.lockAllLive()).thenReturn(activeQuestions(ApplicationQuestionConstants.MAX_ACTIVE_APPLICATION_QUESTIONS));
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        ApplicationQuestionResponse created = service.create(request(ApplicationQuestionType.TEXT, null, null, false), ADMIN);

        assertThat(created.active()).isFalse();
        assertThat(created.sortOrder()).isEqualTo(ApplicationQuestionConstants.MAX_ACTIVE_APPLICATION_QUESTIONS + 1);
    }

    @Test
    @DisplayName("min and max are only allowed on a number question")
    void create_rangeOnlyForNumber() {
        assertThatThrownBy(() -> service.create(request(ApplicationQuestionType.YEAR, 1, 5, true), ADMIN))
                .isInstanceOfSatisfying(ApplicationQuestionInvalidException.class,
                        error -> assertThat(error.getUserMessage()).isEqualTo(ApplicationQuestionConstants.APPLICATION_QUESTION_RANGE_ONLY_NUMBER_MESSAGE));
    }

    @Test
    @DisplayName("a minimum above the maximum is refused")
    void create_minAboveMax() {
        assertThatThrownBy(() -> service.create(request(ApplicationQuestionType.NUMBER, 10, 5, true), ADMIN))
                .isInstanceOfSatisfying(ApplicationQuestionInvalidException.class,
                        error -> assertThat(error.getUserMessage()).isEqualTo(ApplicationQuestionConstants.APPLICATION_QUESTION_RANGE_MESSAGE));
    }

    @Test
    @DisplayName("a number question keeps its bounds")
    void create_numberWithBounds() {
        when(repository.lockAllLive()).thenReturn(List.of());
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        ApplicationQuestionResponse created = service.create(request(ApplicationQuestionType.NUMBER, 0, 500, true), ADMIN);

        assertThat(created.minValue()).isZero();
        assertThat(created.maxValue()).isEqualTo(500);
    }

    @Test
    @DisplayName("update of an unknown question is a not-found error")
    void update_unknown() {
        UUID id = UUID.randomUUID();
        when(repository.findByPublicIdAndDeletedFalse(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(id, request(ApplicationQuestionType.TEXT, null, null, true), ADMIN))
                .isInstanceOf(ApplicationQuestionNotFoundException.class);
    }

    @Test
    @DisplayName("turning a question on is refused at the limit, editing an already active one is not")
    void update_limitOnlyWhenActivating() {
        ApplicationQuestion off = question(1, false);
        ApplicationQuestion on = question(2, true);
        when(repository.findByPublicIdAndDeletedFalse(off.getPublicId())).thenReturn(Optional.of(off));
        when(repository.findByPublicIdAndDeletedFalse(on.getPublicId())).thenReturn(Optional.of(on));
        when(repository.lockAllLive()).thenReturn(activeQuestions(ApplicationQuestionConstants.MAX_ACTIVE_APPLICATION_QUESTIONS));
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        assertThatThrownBy(() -> service.update(off.getPublicId(),
                request(ApplicationQuestionType.TEXT, null, null, true), ADMIN))
                .isInstanceOf(ApplicationQuestionLimitException.class);
        assertThat(service.update(on.getPublicId(), request(ApplicationQuestionType.TEXT, null, null, true), ADMIN)
                .active()).isTrue();
    }

    @Test
    @DisplayName("move down swaps the question with the next one")
    void move_swapsWithNeighbour() {
        ApplicationQuestion first = question(1, true);
        ApplicationQuestion second = question(2, true);
        ApplicationQuestion third = question(3, true);
        when(repository.lockAllLive())
                .thenReturn(new ArrayList<>(List.of(first, second, third)));

        List<ApplicationQuestionResponse> result = service.move(first.getPublicId(), Direction.DOWN, ADMIN);

        assertThat(result).extracting(ApplicationQuestionResponse::publicId)
                .containsExactly(second.getPublicId(), first.getPublicId(), third.getPublicId());
        verify(repository).saveAll(anyList());
    }

    @Test
    @DisplayName("moving the first question up changes nothing and is not audited")
    void move_atTheEnd() {
        ApplicationQuestion first = question(1, true);
        ApplicationQuestion second = question(2, true);
        when(repository.lockAllLive())
                .thenReturn(new ArrayList<>(List.of(first, second)));

        List<ApplicationQuestionResponse> result = service.move(first.getPublicId(), Direction.UP, ADMIN);

        assertThat(result).extracting(ApplicationQuestionResponse::publicId)
                .containsExactly(first.getPublicId(), second.getPublicId());
        verify(repository, never()).saveAll(anyList());
        verify(auditLogService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("questions that share a sort order still swap")
    void move_equalSortOrders() {
        ApplicationQuestion first = question(1, true);
        ApplicationQuestion second = question(1, true);
        when(repository.lockAllLive())
                .thenReturn(new ArrayList<>(List.of(first, second)));

        List<ApplicationQuestionResponse> result = service.move(first.getPublicId(), Direction.DOWN, ADMIN);

        assertThat(result).extracting(ApplicationQuestionResponse::publicId)
                .containsExactly(second.getPublicId(), first.getPublicId());
    }

    @Test
    @DisplayName("delete is soft and switches the question off")
    void delete_isSoft() {
        ApplicationQuestion question = question(1, true);
        when(repository.findByPublicIdAndDeletedFalse(question.getPublicId())).thenReturn(Optional.of(question));

        service.delete(question.getPublicId(), ADMIN);

        ArgumentCaptor<ApplicationQuestion> saved = ArgumentCaptor.forClass(ApplicationQuestion.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().isDeleted()).isTrue();
        assertThat(saved.getValue().isActive()).isFalse();
    }

    @Test
    @DisplayName("the public list carries only what the form needs")
    void listActive_publicShape() {
        ApplicationQuestion question = question(1, true);
        question.setQuestionType(ApplicationQuestionType.URL);
        question.setRequired(true);
        when(repository.findAllByDeletedFalseAndActiveTrueOrderBySortOrderAscIdAsc()).thenReturn(List.of(question));

        assertThat(service.listActive()).singleElement().satisfies(item -> {
            assertThat(item.publicId()).isEqualTo(question.getPublicId());
            assertThat(item.questionType()).isEqualTo(ApplicationQuestionType.URL);
            assertThat(item.required()).isTrue();
        });
    }

    private static ApplicationQuestionRequest choice(List<ApplicationQuestionOption> options) {
        return new ApplicationQuestionRequest("Quy mô", "Scale", ApplicationQuestionType.SINGLE_CHOICE, null, null, true,
                true, options);
    }

    private static ApplicationQuestionOption option(String value, String vi, String en) {
        return new ApplicationQuestionOption(value, vi, en);
    }

    @Test
    @DisplayName("a single-choice question keeps its options, and a blank value gets a generated one")
    void create_singleChoice() {
        when(repository.lockAllLive()).thenReturn(List.of());
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        ApplicationQuestionResponse created = service.create(choice(List.of(
                option("small", " Nhỏ ", " Small "), option(null, "Lớn", "Large"), option("  ", "Rất lớn", "Huge"))), ADMIN);

        assertThat(created.options()).hasSize(3);
        assertThat(created.options().get(0)).isEqualTo(option("small", "Nhỏ", "Small"));
        assertThat(created.options().get(1).value()).matches("o[0-9a-f]{8}");
        assertThat(created.options().get(2).value()).matches("o[0-9a-f]{8}");
        assertThat(created.options().get(1).value()).isNotEqualTo(created.options().get(2).value());
    }

    @Test
    @DisplayName("a single-choice question needs between two and ten options")
    void create_singleChoiceOptionCount() {
        List<ApplicationQuestionOption> eleven = new ArrayList<>();
        for (int index = 0; index < 11; index++) {
            eleven.add(option("v" + index, "Vi " + index, "En " + index));
        }

        assertThatThrownBy(() -> service.create(choice(List.of(option("a", "A", "A"))), ADMIN))
                .isInstanceOfSatisfying(ApplicationQuestionInvalidException.class,
                        error -> assertThat(error.getUserMessage()).isEqualTo(ApplicationQuestionConstants.OPTIONS_COUNT_MESSAGE));
        assertThatThrownBy(() -> service.create(choice(null), ADMIN)).isInstanceOf(ApplicationQuestionInvalidException.class);
        assertThatThrownBy(() -> service.create(choice(eleven), ADMIN)).isInstanceOf(ApplicationQuestionInvalidException.class);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("two options may not share a value")
    void create_singleChoiceDuplicateValues() {

        assertThatThrownBy(() -> service.create(choice(List.of(option("a", "A", "A"), option("a", "B", "B"))), ADMIN))
                .isInstanceOfSatisfying(ApplicationQuestionInvalidException.class,
                        error -> assertThat(error.getUserMessage()).isEqualTo(ApplicationQuestionConstants.OPTION_DUPLICATE_MESSAGE));
    }

    @Test
    @DisplayName("options sent with any other kind of question are dropped")
    void create_optionsIgnoredForOtherKinds() {
        when(repository.lockAllLive()).thenReturn(List.of());
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        ApplicationQuestionResponse created = service.create(new ApplicationQuestionRequest("Vi", "En",
                ApplicationQuestionType.TEXT, null, null, true, true, List.of(option("a", "A", "A"))), ADMIN);

        assertThat(created.options()).isEmpty();
    }

    @Test
    @DisplayName("options that cannot be read are shown as none instead of failing")
    void optionsOf_unreadable() {
        ApplicationQuestion broken = question(1, true);
        broken.setQuestionType(ApplicationQuestionType.SINGLE_CHOICE);
        broken.setOptions("{not json");

        assertThat(service.optionsOf(broken)).isEmpty();
    }

    @Test
    @DisplayName("the public list carries the options of a single-choice question")
    void listActive_options() {
        UUID id = UUID.randomUUID();
        when(repository.lockAllLive()).thenReturn(List.of());
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> {
            ApplicationQuestion saved = call.getArgument(0);
            saved.setPublicId(id);
            return saved;
        });
        ApplicationQuestionResponse created = service.create(choice(List.of(option("a", "A", "A"), option("b", "B", "B"))), ADMIN);
        ApplicationQuestion stored = question(1, true);
        stored.setQuestionType(ApplicationQuestionType.SINGLE_CHOICE);
        stored.setOptions("[{\"value\":\"a\",\"labelVi\":\"A\",\"labelEn\":\"A\"},{\"value\":\"b\",\"labelVi\":\"B\",\"labelEn\":\"B\"}]");
        when(repository.findAllByDeletedFalseAndActiveTrueOrderBySortOrderAscIdAsc()).thenReturn(List.of(stored));

        assertThat(created.options()).hasSize(2);
        assertThat(service.listActive()).singleElement()
                .satisfies(item -> assertThat(item.options()).extracting(ApplicationQuestionOption::value).containsExactly("a", "b"));
    }
}
