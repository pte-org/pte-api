package com.pte.shared.ai;

/**
 * A slot the admin binds to a provider and model. The two {@code BACKUP_*} slots hold the shared backup that every
 * OpenAI-compatible feature falls back to; Azure Speech and Kokoro are other kinds of service and have none.
 */
public enum AiFeature {
    GENERATION_GENERATOR,
    GENERATION_REVIEWER,
    /** Model only: draws with the generator's provider. */
    GENERATION_PICTURE,
    SPEECH_SYNTHESIS,
    CHAT,
    SCORING_TEXT,
    SCORING_AUDIO,
    /** Practice scoring model; unbound = practice uses {@link #SCORING_TEXT}. */
    PRACTICE_SCORING_TEXT,
    BACKUP_TEXT,
    BACKUP_PICTURE;

    /** The shared backup slot this feature falls back to, or null when it has none. */
    public AiFeature backupSlot() {
        return switch (this) {
            case GENERATION_GENERATOR, GENERATION_REVIEWER, CHAT, SCORING_TEXT, PRACTICE_SCORING_TEXT -> BACKUP_TEXT;
            case GENERATION_PICTURE -> BACKUP_PICTURE;
            case SPEECH_SYNTHESIS, SCORING_AUDIO, BACKUP_TEXT, BACKUP_PICTURE -> null;
        };
    }

    /** The provider kind a binding of this slot must use. */
    public AiProviderKind requiredKind() {
        return switch (this) {
            case SPEECH_SYNTHESIS -> AiProviderKind.KOKORO;
            case SCORING_AUDIO -> AiProviderKind.AZURE_SPEECH;
            default -> AiProviderKind.OPENAI_COMPATIBLE;
        };
    }
}
