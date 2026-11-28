package com.pte.itembank.internal.generation.job;

import com.pte.billing.BillingSettingsService;
import com.pte.itembank.domain.enums.PteTaskType;
import com.pte.itembank.internal.generation.config.GenerationLimits;
import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJob;
import com.pte.itembank.internal.generation.dto.SubmitGenerationJobRequest;
import com.pte.itembank.internal.generation.repository.GenerationBatchRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-10: with the generation switch off a new job or preview (a job that does not save) is refused with
 * AI_GENERATION_DISABLED before any lock, row or quota is touched. The existing master flag keeps its own code.
 */
class QuestionGenerationJobServiceAiSwitchTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    private final GenerationJobRepository jobs = mock(GenerationJobRepository.class);
    private final GenerationJobItemRepository items = mock(GenerationJobItemRepository.class);
    private final GenerationTaskTypeCatalog catalog = mock(GenerationTaskTypeCatalog.class);
    private final QuestionGenerationProperties properties = new QuestionGenerationProperties();
    private final AiCapabilityGate gate = mock(AiCapabilityGate.class);
    private final CurrentUser admin = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
    private QuestionGenerationJobService service;

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        GenerationLimits limits = new GenerationLimits(
                mock(BillingSettingsService.class, call -> call.getArgument(1)), properties);
        service = new QuestionGenerationJobService(jobs, items, mock(GenerationBatchRepository.class), catalog,
                properties, limits, new GenerationQuotaGuard(jobs, limits, clock, gate),
                mock(ApplicationEventPublisher.class), clock, gate);
        when(catalog.find("MC_READING_SINGLE")).thenReturn(Optional.of(PteTaskType.MC_READING_SINGLE));
        when(jobs.saveAndFlush(any())).thenAnswer(call -> {
            QuestionGenerationJob job = call.getArgument(0);
            job.setId(7L);
            job.setPublicId(UUID.randomUUID());
            return job;
        });
        when(items.saveAll(any())).thenAnswer(call -> call.getArgument(0));
    }

    private static SubmitGenerationJobRequest request() {
        return new SubmitGenerationJobRequest("MC_READING_SINGLE", "B2", "PRACTICE", "Urban farming", 1);
    }

    @Test
    void aSwitchedOffGenerationRefusesANewJobWithItsOwnCode() {
        when(gate.isEnabled(AiCapability.QUESTION_GENERATION)).thenReturn(false);

        assertThatThrownBy(() -> service.submit(request(), admin))
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo("AI_GENERATION_DISABLED");
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                });

        verify(jobs, never()).lockSubmissions(anyLong());
        verify(jobs, never()).saveAndFlush(any());
    }

    @Test
    void aSwitchedOnGenerationAcceptsTheJob() {
        when(gate.isEnabled(AiCapability.QUESTION_GENERATION)).thenReturn(true);

        assertThat(service.submit(request(), admin).status()).isEqualTo("QUEUED");
    }

    @Test
    void theEnvMasterFlagStillAnswersItsOwnCodeWhenTheSwitchIsOn() {
        properties.setEnabled(false);
        when(gate.isEnabled(AiCapability.QUESTION_GENERATION)).thenReturn(true);

        assertThatThrownBy(() -> service.submit(request(), admin))
                .isInstanceOfSatisfying(DomainException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("GENERATION_DISABLED"));
    }
}
