package com.pte.practice.internal.service;

import com.pte.billing.BillingSettingsService;
import com.pte.practice.internal.config.PracticeScoringProperties;
import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.enums.PracticeScoringStatus;
import com.pte.practice.internal.exception.PracticeSessionException;
import com.pte.practice.internal.messaging.PracticeScoringDispatcher;
import com.pte.practice.internal.repository.PracticeResponseRepository;
import com.pte.scoring.PracticeScoringFailure;
import com.pte.scoring.RubricScaleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-10: practice rate limit and max retries come from platform settings (yml values are only the fallback), and a
 * turned-off practice AI switch leaves a FAILED item that can be retried with the saved answer intact.
 */
class PracticeScoringStateServiceAiSwitchTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    private final PracticeResponseRepository itemRepository = mock(PracticeResponseRepository.class);
    private final PracticeScoringDispatcher dispatcher = mock(PracticeScoringDispatcher.class);
    private final BillingSettingsService settings = mock(BillingSettingsService.class);
    private final PracticeScoringProperties properties = new PracticeScoringProperties();
    private PracticeScoringStateService service;
    private PracticeSession session;
    private PracticeResponse item;

    @BeforeEach
    void setUp() {
        service = new PracticeScoringStateService(itemRepository, dispatcher, properties,
                JsonMapper.builder().build(), mock(RubricScaleService.class), settings);
        when(settings.practiceScoringRateLimitPerMinute(anyInt())).thenAnswer(call -> call.getArgument(0));
        when(settings.practiceScoringMaxRetries(anyInt())).thenAnswer(call -> call.getArgument(0));
        session = new PracticeSession();
        session.setStudentPublicId(UUID.randomUUID());
        session.setTenantId(UUID.randomUUID());
        item = new PracticeResponse();
        item.setPublicId(UUID.randomUUID());
        item.setTaskCode("READ_ALOUD");
        item.setSavedPayload("media-1");
    }

    private void failed(String code, int attempts) {
        item.setScoringStatus(PracticeScoringStatus.FAILED);
        item.setScoringFailureCode(code);
        item.setScoringAttempts(attempts);
    }

    @Test
    void theRateLimitSettingOverridesTheYmlValue() {
        when(settings.practiceScoringRateLimitPerMinute(properties.getRateLimitPerMinute())).thenReturn(2);
        when(itemRepository.countScoringRequestsSince(any(), any())).thenReturn(2L);

        assertThatThrownBy(() -> service.startScoring(session, item, NOW))
                .isInstanceOf(PracticeSessionException.class)
                .hasFieldOrPropertyWithValue("code", "PRACTICE_SCORING_RATE_LIMITED");
        verify(dispatcher, never()).dispatchAfterCommit(any());
    }

    @Test
    void aRaisedRateLimitSettingLetsMoreRequestsThroughThanTheYmlValue() {
        when(settings.practiceScoringRateLimitPerMinute(properties.getRateLimitPerMinute())).thenReturn(50);
        when(itemRepository.countScoringRequestsSince(any(), any())).thenReturn(20L);

        service.startScoring(session, item, NOW);

        assertThat(item.getScoringStatus()).isEqualTo(PracticeScoringStatus.SCORING);
        verify(dispatcher).dispatchAfterCommit(any());
    }

    @Test
    void theMaxRetriesSettingDecidesWhetherAFailedItemCanBeRetried() {
        failed("PROVIDER_UNAVAILABLE", 1);
        when(settings.practiceScoringMaxRetries(properties.getMaxRetries())).thenReturn(0);
        assertThat(service.resultOf(item).retryable()).isFalse();

        when(settings.practiceScoringMaxRetries(properties.getMaxRetries())).thenReturn(5);
        assertThat(service.resultOf(item).retryable()).isTrue();
    }

    @Test
    void aSwitchedOffFailureIsRetryableAndTheSavedAnswerIsKept() {
        item.setScoringStatus(PracticeScoringStatus.SCORING);
        UUID token = UUID.randomUUID();
        item.setScoringDispatchToken(token);
        item.setScoringAttempts(1);
        when(itemRepository.findByPublicIdAndDeletedFalse(item.getPublicId())).thenReturn(Optional.of(item));

        boolean written = service.fail(item.getPublicId(), token, PracticeScoringFailure.AI_DISABLED);

        assertThat(written).isTrue();
        assertThat(item.getScoringStatus()).isEqualTo(PracticeScoringStatus.FAILED);
        assertThat(item.getScoringFailureCode()).isEqualTo("AI_DISABLED");
        assertThat(item.getSavedPayload()).isEqualTo("media-1");
        assertThat(service.resultOf(item).retryable()).isTrue();
        assertThat(PracticeScoringFailure.AI_DISABLED.isRetryable()).isTrue();
    }

    @Test
    void retryAfterTheSwitchIsBackOnStartsANewAttemptOnTheSameAnswer() {
        failed("AI_DISABLED", 1);

        service.retry(session, item, NOW);

        assertThat(item.getScoringStatus()).isEqualTo(PracticeScoringStatus.SCORING);
        assertThat(item.getScoringAttempts()).isEqualTo(2);
        assertThat(item.getSavedPayload()).isEqualTo("media-1");
        verify(dispatcher).dispatchAfterCommit(any());
    }

    @Test
    void aRubricScorerUnavailableFailureIsRetryable() {
        failed("PROVIDER_UNAVAILABLE", 1);

        assertThat(service.resultOf(item).retryable()).isTrue();
        assertThat(PracticeScoringFailure.PROVIDER_UNAVAILABLE.isRetryable()).isTrue();
    }
}
