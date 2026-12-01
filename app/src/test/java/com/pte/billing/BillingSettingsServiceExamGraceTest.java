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
 * FR-01: {@code BillingSettingsService.examAnswerGraceSeconds(int fallbackSeconds)} reads the platform setting
 * {@code exam_answer_grace_seconds}; a missing or invalid row yields the fallback and never throws (a missing
 * setting would otherwise mark the surrounding transaction rollback-only).
 */
@ExtendWith(MockitoExtension.class)
class BillingSettingsServiceExamGraceTest {

    private static final String KEY = "exam_answer_grace_seconds";

    @Mock
    private PlatformSettingService platformSettingService;

    private BillingSettingsService service;

    @BeforeEach
    void setUp() {
        service = new BillingSettingsService(platformSettingService);
    }

    @Test
    void theStoredValueWins() {
        when(platformSettingService.getInteger(KEY)).thenReturn(45);

        assertThat(service.examAnswerGraceSeconds(120)).isEqualTo(45);
    }

    @Test
    void zeroIsAValidStoredValue() {
        when(platformSettingService.getInteger(KEY)).thenReturn(0);

        assertThat(service.examAnswerGraceSeconds(120)).isZero();
    }

    @Test
    void aMissingSettingFallsBack() {
        when(platformSettingService.getInteger(KEY)).thenThrow(new PlatformSettingNotFoundException(KEY));

        assertThat(service.examAnswerGraceSeconds(120)).isEqualTo(120);
    }

    @Test
    void anInvalidSettingFallsBack() {
        when(platformSettingService.getInteger(KEY)).thenThrow(new PlatformSettingInvalidException(KEY));

        assertThat(service.examAnswerGraceSeconds(120)).isEqualTo(120);
    }
}
