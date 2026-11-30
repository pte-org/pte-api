package com.pte.billing;

import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.exception.setting.PlatformSettingInvalidException;
import com.pte.billing.internal.exception.setting.PlatformSettingNotFoundException;
import com.pte.billing.internal.service.PlatformSettingService;
import com.pte.tenancy.TenantSuspensionDurationProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public billing boundary for business settings consumed by other modules. */
@Slf4j
@Service
public class BillingSettingsService implements TenantSuspensionDurationProvider {

    private final PlatformSettingService platformSettingService;

    public BillingSettingsService(PlatformSettingService platformSettingService) {
        this.platformSettingService = platformSettingService;
    }

    /** Returns the SLA used in future tenant-application notifications. */
    public int getTenantApplicationResponseSlaHours() {
        try {
            return platformSettingService.getInteger(
                    BillingConstants.TENANT_APPLICATION_RESPONSE_SLA_HOURS_SETTING_KEY);
        } catch (PlatformSettingNotFoundException exception) {
            // Keep app-first rollout safe until V101 has been applied; invalid stored values still fail loudly.
            return BillingConstants.DEFAULT_TENANT_APPLICATION_RESPONSE_SLA_HOURS;
        }
    }

    /**
     * A question generation limit; {@code fallback} until its setting row exists, or when the stored value is invalid
     * (negative, unparsable, out of range) so a bad row never turns into "unlimited".
     */
    public int questionGenerationLimit(QuestionGenerationLimit limit, int fallback) {
        try {
            return platformSettingService.getInteger(limit.key());
        } catch (PlatformSettingNotFoundException exception) {
            return fallback;
        } catch (PlatformSettingInvalidException exception) {
            log.warn("Invalid platform setting {}; using deployment value {}", limit.key(), fallback);
            return fallback;
        }
    }

    /** Returns the TTL for pending orders in minutes; fallback when the setting row is missing or invalid. */
    public int pendingOrderTtlMinutes(int fallbackMinutes) {
        try {
            return platformSettingService.getInteger(BillingConstants.ORDER_PENDING_TTL_MINUTES_SETTING_KEY);
        } catch (PlatformSettingNotFoundException exception) {
            return fallbackMinutes;
        } catch (PlatformSettingInvalidException exception) {
            log.warn("Invalid platform setting {}; using deployment value {}",
                    BillingConstants.ORDER_PENDING_TTL_MINUTES_SETTING_KEY, fallbackMinutes);
            return fallbackMinutes;
        }
    }

    @Override
    public int defaultSuspensionDays() {
        try {
            return platformSettingService.getInteger(BillingConstants.SUSPENSION_DEFAULT_DAYS_SETTING_KEY);
        } catch (PlatformSettingNotFoundException exception) {
            return 0;
        }
    }

    /** Returns the grace period in seconds for submitting answers after exam end time. */
    public int examAnswerGraceSeconds(int fallbackSeconds) {
        try {
            return platformSettingService.getInteger(BillingConstants.EXAM_ANSWER_GRACE_SECONDS_SETTING_KEY);
        } catch (PlatformSettingNotFoundException exception) {
            return fallbackSeconds;
        } catch (PlatformSettingInvalidException exception) {
            log.warn("Invalid platform setting {}; using fallback value {}",
                    BillingConstants.EXAM_ANSWER_GRACE_SECONDS_SETTING_KEY, fallbackSeconds);
            return fallbackSeconds;
        }
    }

    /**
     * Returns whether an AI capability is enabled per the platform setting.
     * Reads the setting with REQUIRES_NEW propagation to avoid transaction rollback-only issues.
     * Missing or invalid settings default to true (enabled).
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, readOnly = true)
    public boolean aiCapabilityEnabled(String settingKey) {
        try {
            String value = platformSettingService.getValue(settingKey);
            if (value == null || value.isBlank()) {
                log.warn("AI capability setting {} is empty; defaulting to enabled", settingKey);
                return true;
            }
            String normalized = value.trim().toLowerCase();
            if ("true".equals(normalized)) {
                return true;
            } else if ("false".equals(normalized)) {
                return false;
            } else {
                log.warn("AI capability setting {} has invalid value '{}'; defaulting to enabled", settingKey, value);
                return true;
            }
        } catch (PlatformSettingNotFoundException exception) {
            log.warn("AI capability setting {} not found; defaulting to enabled", settingKey);
            return true;
        } catch (Exception ex) {
            log.warn("Error reading AI capability setting {}: {}; defaulting to enabled", settingKey, ex.getMessage());
            return true;
        }
    }

    /** Returns the practice scoring rate limit per minute; fallback when the setting row is missing or invalid. */
    public int practiceScoringRateLimitPerMinute(int fallback) {
        try {
            return platformSettingService.getInteger(BillingConstants.PRACTICE_SCORING_RATE_LIMIT_SETTING_KEY);
        } catch (PlatformSettingNotFoundException exception) {
            return fallback;
        } catch (PlatformSettingInvalidException exception) {
            log.warn("Invalid platform setting {}; using deployment value {}",
                    BillingConstants.PRACTICE_SCORING_RATE_LIMIT_SETTING_KEY, fallback);
            return fallback;
        }
    }

    /** Returns the practice scoring max retries; fallback when the setting row is missing or invalid. */
    public int practiceScoringMaxRetries(int fallback) {
        try {
            return platformSettingService.getInteger(BillingConstants.PRACTICE_SCORING_MAX_RETRIES_SETTING_KEY);
        } catch (PlatformSettingNotFoundException exception) {
            return fallback;
        } catch (PlatformSettingInvalidException exception) {
            log.warn("Invalid platform setting {}; using deployment value {}",
                    BillingConstants.PRACTICE_SCORING_MAX_RETRIES_SETTING_KEY, fallback);
            return fallback;
        }
    }

    /**
     * An AI on/off setting that is not a capability switch (pictures, practice listener). A missing or invalid row
     * falls back to the deployment value; it never throws, so an AI call is not cut off by a settings read.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, readOnly = true)
    public boolean aiSwitch(String settingKey, boolean fallback) {
        try {
            String value = platformSettingService.getValue(settingKey);
            String normalized = value == null ? "" : value.trim().toLowerCase();
            return "true".equals(normalized) || (!"false".equals(normalized) && fallback);
        } catch (RuntimeException exception) {
            log.warn("AI setting {} could not be read ({}); using deployment value {}", settingKey,
                    exception.getClass().getSimpleName(), fallback);
            return fallback;
        }
    }

    /** Chat messages per student per day (0 = unlimited); the deployment value when the row is missing or invalid. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW, readOnly = true)
    public int chatDailyLimit(int fallback) {
        try {
            int limit = platformSettingService.getInteger(BillingConstants.CHAT_DAILY_LIMIT_SETTING_KEY);
            return limit < 0 ? fallback : limit;
        } catch (RuntimeException exception) {
            log.warn("Chat daily limit could not be read ({}); using deployment value {}",
                    exception.getClass().getSimpleName(), fallback);
            return fallback;
        }
    }
}
