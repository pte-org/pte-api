package com.pte.itembank.internal.generation.job;

import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.domain.enums.QuestionPool;
import com.pte.itembank.internal.generation.batch.QuestionGenerationBatchQueryService;
import com.pte.itembank.internal.generation.domain.BatchStatus;
import com.pte.itembank.internal.generation.domain.QuestionGenerationBatch;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJob;
import com.pte.itembank.internal.generation.exception.GenerationRequestInvalidException;
import com.pte.itembank.internal.generation.repository.GenerationBatchRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StepByStepServiceTest {

    private final GenerationJobRepository jobs = mock(GenerationJobRepository.class);
    private final GenerationJobItemRepository items = mock(GenerationJobItemRepository.class);
    private final GenerationBatchRepository batches = mock(GenerationBatchRepository.class);
    private final StepByStepService service = new StepByStepService(jobs, items, batches,
            mock(QuestionGenerationBatchQueryService.class));
    private final CurrentUser admin = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
    private final QuestionGenerationJob job = new QuestionGenerationJob();
    private final UUID publicId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        job.setId(4L);
        job.setPublicId(publicId);
        job.setTaskTypeKey("READ_ALOUD");
        job.setCefrLevel(CefrLevel.B1);
        job.setPool(QuestionPool.EXAM);
        job.setRequestedByUserPublicId(admin.userId());
        when(jobs.findByPublicIdAndDeletedFalse(publicId)).thenReturn(Optional.of(job));
    }

    @Test
    void continueQueuesAJobWaitingAtThatStep() {
        when(jobs.continueHeld(4L, "0:REVIEWED")).thenReturn(1);

        service.continueJob(publicId, 0, "REVIEWED", admin);

        verify(jobs, never()).continueEarly(anyLong(), anyString());
    }

    @Test
    void continueBeforeTheJobGetsThereIsKeptForWhenItDoes() {
        service.continueJob(publicId, 1, "WRITTEN", admin);

        verify(jobs).continueEarly(4L, "1:WRITTEN");
    }

    @Test
    void continueWhileTheBatchIsPausedOnlyStopsTheWaitingSoTheResumeRunsIt() {
        job.setBatchId(7L);
        QuestionGenerationBatch batch = new QuestionGenerationBatch();
        batch.setStatus(BatchStatus.PAUSED);
        when(batches.findById(7L)).thenReturn(Optional.of(batch));

        service.continueJob(publicId, 0, "MEDIA", admin);

        verify(jobs).unhold(4L, -1L, "0:MEDIA");
        verify(jobs, never()).continueHeld(anyLong(), anyString());
    }

    @Test
    void turningStepByStepOffLetsAWaitingJobGoOn() {
        service.setForJob(publicId, false, admin);

        verify(jobs).setStepByStep(4L, -1L, false);
        verify(jobs).continueAllHeld(4L, -1L);
    }

    @Test
    void anUnknownStepIsRefused() {
        assertThatThrownBy(() -> service.continueJob(publicId, 0, "LATER", admin))
                .isInstanceOf(GenerationRequestInvalidException.class);
    }
}
