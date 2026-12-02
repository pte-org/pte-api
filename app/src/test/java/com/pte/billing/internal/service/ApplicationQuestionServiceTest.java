package com.pte.billing.internal.service;

import com.pte.billing.domain.ApplicationQuestion;
import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.constant.BillingConstants;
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
        service = new ApplicationQuestionService(repository, auditLogService);
    }

    private static ApplicationQuestionRequest request(ApplicationQuestionType type, Integer min, Integer max,
            boolean active) {
        return new ApplicationQuestionRequest("  Câu hỏi  ", " Question ", type, min, max, true, active);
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

    @Test
    @DisplayName("create trims both prompts, appends after the last question and audits")
    void create_appendsAndTrims() {
        when(repository.countByDeletedFalseAndActiveTrue()).thenReturn(2L);
        when(repository.findAllByDeletedFalseOrderBySortOrderAscIdAsc())
                .thenReturn(List.of(question(1, true), question(4, true)));
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        ApplicationQuestionResponse created = service.create(request(ApplicationQuestionType.TEXT, null, null, true), ADMIN);

        assertThat(created.promptVi()).isEqualTo("Câu hỏi");
        assertThat(created.promptEn()).isEqualTo("Question");
        assertThat(created.sortOrder()).isEqualTo(5);
        verify(auditLogService).record(eq(ADMIN), eq(BillingConstants.APPLICATION_QUESTION_AGGREGATE), any(),
                eq(BillingConstants.AUDIT_APPLICATION_QUESTION_CREATE), any());
    }

    @Test
    @DisplayName("an active question is refused once ten are already active")
    void create_activeLimit() {
        when(repository.countByDeletedFalseAndActiveTrue())
                .thenReturn((long) BillingConstants.MAX_ACTIVE_APPLICATION_QUESTIONS);

        assertThatThrownBy(() -> service.create(request(ApplicationQuestionType.TEXT, null, null, true), ADMIN))
                .isInstanceOf(ApplicationQuestionLimitException.class);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("an inactive question can be created even when ten are active")
    void create_inactiveIgnoresLimit() {
        when(repository.findAllByDeletedFalseOrderBySortOrderAscIdAsc()).thenReturn(List.of());
        when(repository.save(any(ApplicationQuestion.class))).thenAnswer(call -> call.getArgument(0));

        ApplicationQuestionResponse created = service.create(request(ApplicationQuestionType.TEXT, null, null, false), ADMIN);

        assertThat(created.active()).isFalse();
        assertThat(created.sortOrder()).isEqualTo(1);
    }

    @Test
    @DisplayName("min and max are only allowed on a number question")
    void create_rangeOnlyForNumber() {
        assertThatThrownBy(() -> service.create(request(ApplicationQuestionType.YEAR, 1, 5, true), ADMIN))
                .isInstanceOfSatisfying(ApplicationQuestionInvalidException.class,
                        error -> assertThat(error.getUserMessage()).isEqualTo(BillingConstants.APPLICATION_QUESTION_RANGE_ONLY_NUMBER_MESSAGE));
    }

    @Test
    @DisplayName("a minimum above the maximum is refused")
    void create_minAboveMax() {
        assertThatThrownBy(() -> service.create(request(ApplicationQuestionType.NUMBER, 10, 5, true), ADMIN))
                .isInstanceOfSatisfying(ApplicationQuestionInvalidException.class,
                        error -> assertThat(error.getUserMessage()).isEqualTo(BillingConstants.APPLICATION_QUESTION_RANGE_MESSAGE));
    }

    @Test
    @DisplayName("a number question keeps its bounds")
    void create_numberWithBounds() {
        when(repository.countByDeletedFalseAndActiveTrue()).thenReturn(0L);
        when(repository.findAllByDeletedFalseOrderBySortOrderAscIdAsc()).thenReturn(List.of());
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
        when(repository.countByDeletedFalseAndActiveTrue())
                .thenReturn((long) BillingConstants.MAX_ACTIVE_APPLICATION_QUESTIONS);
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
        when(repository.findAllByDeletedFalseOrderBySortOrderAscIdAsc())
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
        when(repository.findAllByDeletedFalseOrderBySortOrderAscIdAsc())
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
        when(repository.findAllByDeletedFalseOrderBySortOrderAscIdAsc())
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
}
