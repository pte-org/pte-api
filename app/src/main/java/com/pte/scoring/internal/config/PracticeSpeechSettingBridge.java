package com.pte.scoring.internal.config;

import com.pte.billing.BillingSettingsService;
import org.springframework.context.annotation.Configuration;

/**
 * Lets the admin's "practice speaking is heard by Azure" setting decide the practice route, read on every answer; the
 * deployment's {@code scoring.ai.practice-speech-vendor} is the value used when the setting cannot be read.
 */
@Configuration
public class PracticeSpeechSettingBridge {

    private static final String SETTING_KEY = "ai_practice_speech_azure";

    public PracticeSpeechSettingBridge(AiProviderProperties properties, BillingSettingsService settings) {
        boolean deploymentUsesModel = properties.practiceSpeechUsesModel();
        properties.setPracticeSpeechUsesModelSource(() -> !settings.aiSwitch(SETTING_KEY, !deploymentUsesModel));
    }
}
