package com.pte.shared.ai;

import java.util.EnumSet;
import java.util.Set;

/**
 * A feature the admin binds to a provider and model, with an optional backup of its own. The main connection and the
 * backup must be of a kind the feature accepts: Kokoro reads aloud, Azure Speech scores exam pronunciation, practice
 * speaking takes Azure or a model that hears audio, and everything else an OpenAI-compatible model.
 */
public enum AiFeature {
    GENERATION_GENERATOR,
    GENERATION_REVIEWER,
    /** Its main model draws with the generator's provider; its backup has a provider of its own. */
    GENERATION_PICTURE,
    SPEECH_SYNTHESIS,
    CHAT,
    SCORING_TEXT,
    SCORING_AUDIO,
    /** Practice scoring model; unbound = practice uses {@link #SCORING_TEXT}. */
    PRACTICE_SCORING_TEXT,
    /**
     * Practice speaking: the Azure Speech that hears it, as in the exam; unbound = the exam's {@link #SCORING_AUDIO}.
     * The transcript is read by the practice scoring model ({@link #PRACTICE_SCORING_TEXT}).
     */
    PRACTICE_SCORING_AUDIO;

    private static final Set<AiProviderKind> OPENAI = EnumSet.of(AiProviderKind.OPENAI_COMPATIBLE);

    /** The provider kinds a main connection or a backup of this feature may use. */
    public Set<AiProviderKind> acceptedKinds() {
        return switch (this) {
            case SPEECH_SYNTHESIS -> EnumSet.of(AiProviderKind.KOKORO);
            case SCORING_AUDIO, PRACTICE_SCORING_AUDIO -> EnumSet.of(AiProviderKind.AZURE_SPEECH);
            default -> OPENAI;
        };
    }

    public boolean accepts(AiProviderKind kind) {
        return acceptedKinds().contains(kind);
    }

    /** A text feature: "apply this backup to every text feature" sets the backup of these. */
    public boolean isText() {
        return switch (this) {
            case GENERATION_GENERATOR, GENERATION_REVIEWER, CHAT, SCORING_TEXT, PRACTICE_SCORING_TEXT -> true;
            default -> false;
        };
    }
}
