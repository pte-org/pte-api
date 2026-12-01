package com.pte.itembank.internal.generation.batch;

import com.pte.billing.BillingSettingsService;
import com.pte.itembank.internal.generation.batch.dto.SubmitGenerationBatchRequest;
import com.pte.itembank.internal.generation.config.GenerationLimits;
import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import com.pte.itembank.internal.generation.job.GenerationQuotaGuard;
import com.pte.itembank.internal.generation.repository.GenerationBatchRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** FR-10: a switched-off generation refuses a new batch with AI_GENERATION_DISABLED before validating or locking. */
class QuestionGenerationBatchServiceAiSwitchTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC);

    private final BatchRequestValidator validator = mock(BatchRequestValidator.class);
    private final GenerationJobRepository jobs = mock(GenerationJobRepository.class);
    private final GenerationBatchRepository batches = mock(GenerationBatchRepository.class);
    private final AiCapabilityGate gate = mock(AiCapabilityGate.class);
    private final QuestionGenerationProperties properties = new QuestionGenerationProperties();
    private final GenerationLimits limits =
            new GenerationLimits(mock(BillingSettingsService.class, call -> call.getArgument(1)), properties);
    private final QuestionGenerationBatchService service = new QuestionGenerationBatchService(validator, jobs,
            mock(GenerationJobItemRepository.class), batches, limits, mock(AuditLogService.class),
            mock(QuestionGenerationBatchQueryService.class), new GenerationQuotaGuard(jobs, limits, CLOCK, gate),
            mock(ApplicationEventPublisher.class), CLOCK, gate);
    private final CurrentUser staff = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_STAFF"));

    @Test
    void aSwitchedOffGenerationRefusesANewBatch() {
        when(gate.isEnabled(AiCapability.QUESTION_GENERATION)).thenReturn(false);

        assertThatThrownBy(() -> service.submit(new SubmitGenerationBatchRequest("PRACTICE", List.of()), staff))
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo("AI_GENERATION_DISABLED");
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                });

        verifyNoInteractions(validator, batches);
        verify(jobs, never()).lockSubmissions(anyLong());
        verify(jobs, never()).saveAllAndFlush(any());
    }
}
