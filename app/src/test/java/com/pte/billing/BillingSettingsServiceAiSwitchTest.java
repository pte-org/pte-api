package com.pte.billing;

import com.pte.billing.internal.exception.setting.PlatformSettingInvalidException;
import com.pte.billing.internal.exception.setting.PlatformSettingNotFoundException;
import com.pte.billing.internal.service.PlatformSettingService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * FR-10: AI switches and the practice scoring limits are platform settings read through the billing boundary. A
 * missing or bad row falls back (AI on / yml value) and the switch read is isolated in its own transaction so a
 * missing row can never make the caller's scoring transaction rollback-only (H6).
 */
class BillingSettingsServiceAiSwitchTest {

    private final PlatformSettingService platformSettings = mock(PlatformSettingService.class);
    private final BillingSettingsService service = new BillingSettingsService(platformSettings);

    @Test
    void aStoredFalseTurnsTheCapabilityOff() {
        when(platformSettings.getValue("ai_chat_enabled")).thenReturn("false");

        assertThat(service.aiCapabilityEnabled("ai_chat_enabled")).isFalse();
    }

    @Test
    void aStoredTrueKeepsItOn() {
        when(platformSettings.getValue("ai_chat_enabled")).thenReturn("true");

        assertThat(service.aiCapabilityEnabled("ai_chat_enabled")).isTrue();
    }

    @Test
    void aMissingRowMeansEnabled() {
        when(platformSettings.getValue("ai_chat_enabled"))
                .thenThrow(new PlatformSettingNotFoundException("ai_chat_enabled"));

        assertThat(service.aiCapabilityEnabled("ai_chat_enabled")).isTrue();
    }

    @Test
    void anUnparsableValueMeansEnabled() {
        when(platformSettings.getValue("ai_chat_enabled")).thenReturn("maybe");

        assertThat(service.aiCapabilityEnabled("ai_chat_enabled")).isTrue();
    }

    @Test
    void theSwitchIsReadInItsOwnReadOnlyTransaction() throws NoSuchMethodException {
        Method method = BillingSettingsService.class.getMethod("aiCapabilityEnabled", String.class);

        Transactional transactional = method.getAnnotation(Transactional.class);
        assertThat(transactional).as("@Transactional on aiCapabilityEnabled").isNotNull();
        assertThat(transactional.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transactional.readOnly()).isTrue();
    }

    @Test
    void practiceRateLimitComesFromTheSettingWithTheYmlValueAsFallback() {
        when(platformSettings.getInteger("practice_scoring_rate_limit_per_minute")).thenReturn(4);
        assertThat(service.practiceScoringRateLimitPerMinute(10)).isEqualTo(4);

        doThrow(new PlatformSettingNotFoundException("practice_scoring_rate_limit_per_minute"))
                .when(platformSettings).getInteger("practice_scoring_rate_limit_per_minute");
        assertThat(service.practiceScoringRateLimitPerMinute(10)).isEqualTo(10);

        doThrow(new PlatformSettingInvalidException("practice_scoring_rate_limit_per_minute"))
                .when(platformSettings).getInteger("practice_scoring_rate_limit_per_minute");
        assertThat(service.practiceScoringRateLimitPerMinute(10)).isEqualTo(10);
    }

    @Test
    void practiceMaxRetriesComesFromTheSettingWithTheYmlValueAsFallback() {
        when(platformSettings.getInteger("practice_scoring_max_retries")).thenReturn(0);
        assertThat(service.practiceScoringMaxRetries(2)).isZero();

        doThrow(new PlatformSettingNotFoundException("practice_scoring_max_retries"))
                .when(platformSettings).getInteger("practice_scoring_max_retries");
        assertThat(service.practiceScoringMaxRetries(2)).isEqualTo(2);

        doThrow(new PlatformSettingInvalidException("practice_scoring_max_retries"))
                .when(platformSettings).getInteger("practice_scoring_max_retries");
        assertThat(service.practiceScoringMaxRetries(2)).isEqualTo(2);
    }
}
