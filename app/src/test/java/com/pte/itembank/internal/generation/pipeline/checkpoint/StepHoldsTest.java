package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.domain.enums.QuestionPool;
import com.pte.itembank.internal.generation.pipeline.JobClaim;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StepHoldsTest {

    private final ItemCheckpointStore store = mock(ItemCheckpointStore.class);
    private final GenerationJobRepository jobs = mock(GenerationJobRepository.class);
    private final StepHolds holds = new StepHolds(store, jobs);
    private final JobClaim claim = new JobClaim(9L, UUID.randomUUID(), UUID.randomUUID(), "READ_ALOUD", CefrLevel.B1,
            QuestionPool.EXAM, null, "worker-1");
    private final ItemCheckpoint written = new ItemCheckpoint(ItemCheckpoint.Stage.WRITTEN, 1, null, null, null, null,
            null, 5);

    @Test
    void aJobThatIsNotStepByStepKeepsTheCheckpointAndGoesOn() {
        holds.reached(claim, 0, written);

        verify(store).save(claim, 0, written);
    }

    @Test
    void aStepByStepJobStopsAtTheStepItReached() {
        when(jobs.isStepByStep(9L)).thenReturn(true);

        assertThatThrownBy(() -> holds.reached(claim, 2, written))
                .isInstanceOfSatisfying(GenerationHeldException.class,
                        held -> assertThat(held.stage()).isEqualTo("2:WRITTEN"));
        verify(store).save(any(), anyInt(), any());
    }

    @Test
    void aContinueThatCameEarlyLetsTheJobGoPastTheStep() {
        when(jobs.isStepByStep(9L)).thenReturn(true);
        when(jobs.useEarlyContinue(9L, "0:WRITTEN")).thenReturn(1);

        holds.reached(claim, 0, written);

        verify(jobs).useEarlyContinue(9L, "0:WRITTEN");
    }

    @Test
    void theCheckpointIsKeptWhenTheQuestionStopsAtTheStep() throws NoSuchMethodException {
        org.springframework.transaction.annotation.Transactional tx = StepHolds.class
                .getMethod("reached", com.pte.itembank.internal.generation.pipeline.JobClaim.class, int.class,
                        ItemCheckpoint.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);

        org.assertj.core.api.Assertions.assertThat(tx.noRollbackFor()).contains(GenerationHeldException.class);
    }

    @Test
    void aNewRoundDropsAContinueKeptForTheRoundBefore() {
        holds.newRound(claim);

        org.mockito.Mockito.verify(jobs).clearEarlyContinue(9L);
    }
}
