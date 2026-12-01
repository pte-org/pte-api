package com.pte.billing;

import com.pte.billing.internal.exception.setting.PlatformSettingInvalidException;
import com.pte.billing.internal.exception.setting.PlatformSettingNotFoundException;
import com.pte.billing.internal.service.PlatformSettingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * FR-13: {@code BillingSettingsService.pendingOrderTtlMinutes(int fallbackMinutes)} reads the platform setting
 * {@code order_pending_ttl_minutes}; a missing or invalid row yields the fallback (never throws, never marks the
 * surrounding transaction rollback-only).
 */
@ExtendWith(MockitoExtension.class)
class BillingSettingsServicePendingOrderTtlTest {

    private static final String KEY = "order_pending_ttl_minutes";

    @Mock
    private PlatformSettingService platformSettingService;

    private BillingSettingsService service;

    @BeforeEach
    void setUp() {
        service = new BillingSettingsService(platformSettingService);
    }

    @Test
    void theStoredValueWins() {
        when(platformSettingService.getInteger(KEY)).thenReturn(2);

        assertThat(service.pendingOrderTtlMinutes(1440)).isEqualTo(2);
    }

    @Test
    void aMissingSettingFallsBack() {
        when(platformSettingService.getInteger(KEY)).thenThrow(new PlatformSettingNotFoundException(KEY));

        assertThat(service.pendingOrderTtlMinutes(1440)).isEqualTo(1440);
    }

    @Test
    void anInvalidSettingFallsBack() {
        when(platformSettingService.getInteger(KEY)).thenThrow(new PlatformSettingInvalidException(KEY));

        assertThat(service.pendingOrderTtlMinutes(1440)).isEqualTo(1440);
    }
}
