package com.pte.itembank.internal.service.tasktype.lifecycle;

import com.pte.itembank.domain.QuestionType;
import com.pte.itembank.internal.exception.InvalidQuestionStatusTransitionException;
import com.pte.itembank.internal.repository.QuestionTypeRepository;
import com.pte.itembank.internal.service.tasktype.RuntimeContractResolver;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskTypeReactivateTest {

    private final QuestionTypeRepository repository = mock(QuestionTypeRepository.class);
    private final TaskTypeGovernanceService service =
            new TaskTypeGovernanceService(repository, mock(RuntimeContractResolver.class), null);

    private QuestionType taskType(String status) {
        QuestionType type = new QuestionType();
        type.setPublicId(UUID.randomUUID());
        type.setCode("REPEAT_SENTENCE");
        type.setTaskTypeKey("REPEAT_SENTENCE");
        type.setSection(com.pte.itembank.domain.enums.PteSection.SPEAKING);
        type.setLifecycleStatus(status);
        type.setActive(false);
        when(repository.findByPublicIdAndDeletedFalse(type.getPublicId())).thenReturn(Optional.of(type));
        when(repository.save(any(QuestionType.class))).thenAnswer(call -> call.getArgument(0));
        return type;
    }

    @Test
    void aRetiredTaskTypeGoesBackInUseWithoutAnotherReview() {
        QuestionType retired = taskType("RETIRED");

        service.reactivate(retired.getPublicId(), null);

        assertThat(retired.getLifecycleStatus()).isEqualTo("ACTIVE");
        assertThat(retired.isActive()).isTrue();
    }

    @Test
    void onlyARetiredTaskTypeCanBeReactivated() {
        QuestionType draft = taskType("DRAFT");

        assertThatThrownBy(() -> service.reactivate(draft.getPublicId(), null))
                .isInstanceOf(InvalidQuestionStatusTransitionException.class);
        verify(repository, never()).save(any());
    }
}
