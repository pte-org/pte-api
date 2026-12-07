package com.pte.itembank.internal.service.tasktype;

import com.pte.itembank.TaskRuntimeContractService;
import com.pte.itembank.domain.QuestionType;
import com.pte.itembank.dto.response.TaskTypeAvailabilityResponse;
import com.pte.itembank.internal.repository.QuestionTypeRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskTypeAvailabilityTest {

    private final QuestionTypeRepository repository = mock(QuestionTypeRepository.class);
    private final TaskTypeCapabilityService service =
            new TaskTypeCapabilityService(repository, mock(TaskRuntimeContractService.class));

    @Test
    void anEmptyDisplayNameIsNotReportedAsTaken() {
        when(repository.findByTaskTypeKey(anyString())).thenReturn(Optional.empty());

        TaskTypeAvailabilityResponse response = service.checkAvailability("HI", "", null);

        assertThat(response.displayName().available()).isTrue();
        assertThat(response.displayName().conflictCode()).isNull();
        assertThat(response.taskTypeKey().available()).isTrue();
    }

    @Test
    void anEmptyKeyIsNotReportedAsTakenButAUsedNameStillIs() {
        QuestionType readAloud = new QuestionType();
        readAloud.setPublicId(java.util.UUID.randomUUID());
        when(repository.findByNormalizedDisplayName(anyString())).thenReturn(Optional.of(readAloud));

        TaskTypeAvailabilityResponse response = service.checkAvailability("  ", "Read Aloud", null);

        assertThat(response.taskTypeKey().available()).isTrue();
        assertThat(response.displayName().available()).isFalse();
    }
}
