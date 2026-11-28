package com.pte.billing;

import com.pte.billing.internal.constant.BillingConstants;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

/**
 * Implements AI capability gating by checking both environment flags (provider/key availability)
 * and platform settings (admin toggles). Effective enablement = env AND setting.
 * If a setting read fails, returns true (enabled) with a warning to avoid disabling AI due to
 * infrastructure issues.
 */
@Slf4j
@Service
public class BillingAiCapabilityGate implements AiCapabilityGate {

    private final BillingSettingsService billingSettingsService;
    private final Environment environment;

    public BillingAiCapabilityGate(BillingSettingsService billingSettingsService, Environment environment) {
        this.billingSettingsService = billingSettingsService;
        this.environment = environment;
    }

    @Override
    public boolean isEnabled(AiCapability capability) {
        return isEnvironmentEnabled(capability) && isSettingEnabled(capability);
    }

    /** Scoring has no deployment switch of its own: the provider is always wired, so only the setting can stop it. */
    private boolean isEnvironmentEnabled(AiCapability capability) {
        return switch (capability) {
            case QUESTION_GENERATION -> isFlagOn(BillingConstants.QUESTION_GENERATION_ENV_FLAG);
            case CHAT -> isFlagOn(BillingConstants.CHAT_AI_ENV_FLAG);
            case EXAM_SCORING, PRACTICE_SCORING -> true;
        };
    }

    private boolean isFlagOn(String property) {
        return environment.getProperty(property, Boolean.class, false);
    }

    private static String settingKey(AiCapability capability) {
        return switch (capability) {
            case QUESTION_GENERATION -> BillingConstants.AI_QUESTION_GENERATION_ENABLED_SETTING_KEY;
            case EXAM_SCORING -> BillingConstants.AI_EXAM_SCORING_ENABLED_SETTING_KEY;
            case PRACTICE_SCORING -> BillingConstants.AI_PRACTICE_SCORING_ENABLED_SETTING_KEY;
            case CHAT -> BillingConstants.AI_CHAT_ENABLED_SETTING_KEY;
        };
    }

    /** A failed read must never switch AI off: fall back to enabled and leave a warning. */
    private boolean isSettingEnabled(AiCapability capability) {
        String key = settingKey(capability);
        try {
            return billingSettingsService.aiCapabilityEnabled(key);
        } catch (RuntimeException ex) {
            log.warn("AI capability setting {} could not be read ({}); treating it as enabled", key,
                    ex.getClass().getSimpleName());
            return true;
        }
    }
}
