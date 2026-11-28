package com.pte.billing.internal.service;

import com.pte.billing.domain.PlatformSetting;
import com.pte.billing.internal.controller.PlatformSettingController;
import com.pte.billing.internal.dto.request.PlatformSettingBatchRequest;
import com.pte.billing.internal.dto.request.PlatformSettingChangeRequest;
import com.pte.billing.internal.exception.setting.PlatformSettingValidationException;
import com.pte.billing.internal.repository.PlatformSettingRepository;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-10: the four AI keys accept only true/false, the practice limits accept integers in range, every change is
 * audited, and only PLATFORM_ADMIN reaches the endpoint.
 */
class PlatformSettingServiceAiSwitchTest {

    private final PlatformSettingRepository repository = mock(PlatformSettingRepository.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final CurrentUser admin = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
    private PlatformSettingService service;

    @BeforeEach
    void setUp() {
        service = new PlatformSettingService(repository, audit);
        when(repository.saveAllAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    private PlatformSetting stored(String key, String value) {
        PlatformSetting setting = new PlatformSetting();
        setting.setKey(key);
        setting.setValue(value);
        setting.setDescription("Test setting");
        when(repository.findByKey(key)).thenReturn(Optional.of(setting));
        return setting;
    }

    private void update(String key, String value) {
        service.updateBatch(new PlatformSettingBatchRequest(List.of(new PlatformSettingChangeRequest(key, value))),
                admin);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ai_question_generation_enabled", "ai_exam_scoring_enabled",
            "ai_practice_scoring_enabled", "ai_chat_enabled"})
    void anAiSwitchAcceptsFalseAndTrue(String key) {
        PlatformSetting setting = stored(key, "true");

        update(key, "false");
        assertThat(setting.getValue()).isEqualTo("false");

        update(key, "true");
        assertThat(setting.getValue()).isEqualTo("true");
    }

    @ParameterizedTest
    @ValueSource(strings = {"yes", "1", "0", "on", "maybe", "5"})
    void anAiSwitchRejectsAnythingButTrueOrFalse(String value) {
        PlatformSetting setting = stored("ai_chat_enabled", "true");

        assertThatThrownBy(() -> update("ai_chat_enabled", value))
                .isInstanceOf(PlatformSettingValidationException.class);

        assertThat(setting.getValue()).isEqualTo("true");
        verify(repository, never()).saveAllAndFlush(any());
    }

    @Test
    void aSwitchChangeIsAuditedWithTheCallerKeyAndTheValues() {
        stored("ai_exam_scoring_enabled", "true");

        update("ai_exam_scoring_enabled", "false");

        verify(audit).record(eq(admin), anyString(), eq("ai_exam_scoring_enabled"), anyString(), contains("true"));
    }

    @Test
    void anUnchangedSwitchWritesNoAudit() {
        stored("ai_exam_scoring_enabled", "true");

        update("ai_exam_scoring_enabled", "true");

        verify(audit, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void theSwitchReadsTheNewValueRightAfterTheChange() {
        stored("ai_chat_enabled", "true");
        assertThat(service.getValue("ai_chat_enabled")).isEqualTo("true");

        update("ai_chat_enabled", "false");

        assertThat(service.getValue("ai_chat_enabled")).isEqualTo("false");
    }

    @Test
    void practiceLimitsAcceptIntegersInRange() {
        PlatformSetting rate = stored("practice_scoring_rate_limit_per_minute", "10");
        PlatformSetting retries = stored("practice_scoring_max_retries", "2");

        update("practice_scoring_rate_limit_per_minute", "3");
        update("practice_scoring_max_retries", "0");

        assertThat(rate.getValue()).isEqualTo("3");
        assertThat(retries.getValue()).isEqualTo("0");
    }

    @Test
    void practiceLimitsRejectValuesOutsideTheirRange() {
        stored("practice_scoring_rate_limit_per_minute", "10");
        stored("practice_scoring_max_retries", "2");

        assertThatThrownBy(() -> update("practice_scoring_rate_limit_per_minute", "0"))
                .isInstanceOf(PlatformSettingValidationException.class);
        assertThatThrownBy(() -> update("practice_scoring_max_retries", "-1"))
                .isInstanceOf(PlatformSettingValidationException.class);
        assertThatThrownBy(() -> update("practice_scoring_max_retries", "many"))
                .isInstanceOf(PlatformSettingValidationException.class);
    }

    @Test
    void onlyPlatformAdminReachesTheSettingsEndpoint() {
        PreAuthorize onClass = PlatformSettingController.class.getAnnotation(PreAuthorize.class);

        assertThat(onClass).isNotNull();
        assertThat(onClass.value()).isEqualTo("hasRole('PLATFORM_ADMIN')");
        for (Method method : PlatformSettingController.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers())) {
                assertThat(method.getAnnotation(PreAuthorize.class))
                        .as("no method-level PreAuthorize may widen access on " + method.getName()).isNull();
            }
        }
        assertThat(Arrays.stream(PlatformSettingController.class.getDeclaredMethods()).count()).isPositive();
    }
}
