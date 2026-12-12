package com.pte.itembank.internal.generation.worker;

import com.pte.itembank.internal.generation.live.GenerationLiveFeed;
import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.domain.enums.QuestionPool;
import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import com.pte.itembank.internal.generation.domain.JobStatus;
import com.pte.itembank.internal.generation.pipeline.GenerationItemStateService;
import com.pte.itembank.internal.generation.pipeline.GenerationPipeline;
import com.pte.itembank.internal.generation.pipeline.JobClaim;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** FR-10: a running job treats a switched-off generation like an unavailable provider and makes no further call. */
class GenerationJobRunnerAiSwitchTest {

    private final JobLeaseService leases = mock(JobLeaseService.class);
    private final GenerationItemStateService itemState = mock(GenerationItemStateService.class);
    private final GenerationPipeline pipeline = mock(GenerationPipeline.class);
    private final GenerationCallerResolver callers = mock(GenerationCallerResolver.class);
    private final AiCapabilityGate gate = mock(AiCapabilityGate.class);
    private final GenerationJobRunner runner = new GenerationJobRunner(leases, itemState, pipeline, callers,
            new QuestionGenerationProperties(), gate, mock(GenerationLiveFeed.class));
    private final JobClaim claim = new JobClaim(5L, UUID.randomUUID(), UUID.randomUUID(), "MC_READING_SINGLE",
            CefrLevel.B2, QuestionPool.PRACTICE, null, "worker-1");

    @Test
    void aSwitchedOffGenerationStopsTheJobAsProviderUnavailableWithoutCallingThePipeline() {
        when(gate.isEnabled(AiCapability.QUESTION_GENERATION)).thenReturn(false);
        when(callers.resolve(claim.requesterId())).thenReturn(
                Optional.of(new CurrentUser(claim.requesterId(), null, List.of("PLATFORM_ADMIN"))));
        when(itemState.pendingIndexes(5L)).thenReturn(List.of(0, 1, 2));
        when(leases.leaseState(claim)).thenReturn(LeaseState.HELD);
        when(leases.renewLease(claim)).thenReturn(true);

        runner.run(claim);

        verifyNoInteractions(pipeline);
        verify(itemState).failOpen(claim, "GENERATION_PROVIDER_UNAVAILABLE");
        verify(leases).finish(claim, JobStatus.FAILED, "GENERATION_PROVIDER_UNAVAILABLE");
    }
}
