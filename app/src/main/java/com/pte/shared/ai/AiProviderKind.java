package com.pte.shared.ai;

/** What a provider speaks, which decides the fields it needs: a URL or a region, and whether it has models. */
public enum AiProviderKind {
    /** {@code /chat/completions}, {@code /images/generations}, {@code /models}: URL, key, model. */
    OPENAI_COMPATIBLE,
    /** Azure short-audio speech assessment: region and key, no URL, no model. */
    AZURE_SPEECH,
    /** Kokoro text to speech: URL and an optional key, no model. */
    KOKORO
}
