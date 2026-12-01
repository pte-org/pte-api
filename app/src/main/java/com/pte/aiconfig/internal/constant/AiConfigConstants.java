package com.pte.aiconfig.internal.constant;

import java.util.List;

/** Names, codes and fixed values of the AI configuration module. */
public final class AiConfigConstants {

    public static final String PROPERTY_PREFIX = "aiconfig";

    /** Provider names given to what the environment configured, on the first start. */
    public static final String SEED_GATEWAY_NAME = "Capstone";
    public static final String SEED_PRIMARY_NAME = "CLIProxyAPI";
    public static final String SEED_SCORING_GATEWAY_NAME = "Scoring gateway";
    public static final String SEED_KOKORO_NAME = "Kokoro";
    public static final String SEED_AZURE_NAME = "Azure Speech";
    public static final String DEFAULT_GATEWAY_MODEL = "Capstone";

    /** Properties read from the environment when seeding (resolved names, so their own env fallbacks apply). */
    public static final String ENV_GATEWAY_URL = "itembank.generation.llm.base-url";
    public static final String ENV_GATEWAY_KEY = "itembank.generation.llm.api-key";
    public static final String ENV_GATEWAY_GENERATOR_MODEL = "itembank.generation.llm.generator-model";
    public static final String ENV_GATEWAY_REVIEWER_MODEL = "itembank.generation.llm.reviewer-model";
    public static final String ENV_GATEWAY_PICTURE_MODEL = "itembank.generation.llm.image-model";
    public static final String ENV_PRIMARY_URL = "itembank.generation.primary.base-url";
    public static final String ENV_PRIMARY_KEY = "itembank.generation.primary.api-key";
    public static final String ENV_PRIMARY_GENERATOR_MODEL = "itembank.generation.primary.generator-model";
    public static final String ENV_PRIMARY_REVIEWER_MODEL = "itembank.generation.primary.reviewer-model";
    public static final String ENV_PRIMARY_PICTURE_MODEL = "itembank.generation.primary.image-model";
    /** "azure" binds practice speaking to Azure on the first start; anything else leaves it to the scoring model. */
    public static final String ENV_PRACTICE_SPEECH_VENDOR = "scoring.ai.practice-speech-vendor";
    public static final String PRACTICE_SPEECH_AZURE = "azure";
    public static final String ENV_KOKORO_URL = "itembank.generation.kokoro.base-url";
    public static final String ENV_KOKORO_KEY = "itembank.generation.kokoro.api-key";
    public static final String ENV_CHAT_MODEL = "chat.ai.model";
    public static final String ENV_SCORING_URL = "scoring.ai.gateway.base-url";
    public static final String ENV_SCORING_KEY = "scoring.ai.gateway.api-key";
    public static final String ENV_SCORING_MODEL = "scoring.ai.gateway.model";
    public static final String ENV_AZURE_KEY = "scoring.ai.azure.speech-key";
    public static final String ENV_AZURE_REGION = "scoring.ai.azure.speech-region";

    public static final int KEY_LAST_CHARS = 4;
    public static final int MASTER_KEY_BYTES = 32;
    /** How often an instance asks the database whether another instance saved a change. */
    public static final long REVISION_CHECK_MILLIS = 1_000L;

    public static final String MASTER_KEY_INVALID =
            "AI_SECRETS_MASTER_KEY must be base64 of exactly 32 bytes (openssl rand -base64 32)";
    public static final String SECRET_UNREADABLE = "AI_SECRET_UNREADABLE";

    /** Machine-readable codes of the admin API. */
    public static final String AI_PROVIDER_ADDRESS_REFUSED = "AI_PROVIDER_ADDRESS_REFUSED";
    public static final String AI_PROVIDER_UNREACHABLE = "AI_PROVIDER_UNREACHABLE";
    public static final String AI_PROVIDER_NOT_FOUND = "AI_PROVIDER_NOT_FOUND";
    public static final String AI_REAUTH_FAILED = "AI_REAUTH_FAILED";
    public static final String AI_PROVIDER_KEY_MISSING = "AI_PROVIDER_KEY_MISSING";
    public static final String AI_PROVIDER_NAME_TAKEN = "AI_PROVIDER_NAME_TAKEN";
    public static final String AI_PROVIDER_FIELDS_INVALID = "AI_PROVIDER_FIELDS_INVALID";
    public static final String AI_PROVIDER_IN_USE = "AI_PROVIDER_IN_USE";
    public static final String AI_PROVIDER_TEST_FAILED = "AI_PROVIDER_TEST_FAILED";
    public static final String AI_PROVIDER_TEST_MODEL_REQUIRED = "AI_PROVIDER_TEST_MODEL_REQUIRED";
    public static final String AI_PROVIDER_KIND_MISMATCH = "AI_PROVIDER_KIND_MISMATCH";
    public static final String AI_FEATURE_NOT_BINDABLE = "AI_FEATURE_NOT_BINDABLE";
    public static final String AI_MODEL_REQUIRED = "AI_MODEL_REQUIRED";
    public static final String AI_SECRETS_NOT_CONFIGURED = "AI_SECRETS_NOT_CONFIGURED";

    /** Failure codes of a connection test or a model list. */
    public static final String PROBE_UNAUTHORIZED = "UNAUTHORIZED";
    public static final String PROBE_MODEL_NOT_FOUND = "MODEL_NOT_FOUND";
    public static final String PROBE_UNREACHABLE = "UNREACHABLE";
    public static final String PROBE_ADDRESS_REFUSED = "ADDRESS_REFUSED";
    public static final String PROBE_UNAVAILABLE = "UNAVAILABLE";
    public static final String PROBE_EMPTY_RESPONSE = "EMPTY_RESPONSE";
    public static final String PROBE_REJECTED = "REJECTED";
    /** The model answered but drew nothing: it cannot be a picture model. */
    public static final String PROBE_NO_PICTURE = "NO_PICTURE";
    /** The model answered without hearing the recording: it cannot score speaking. */
    public static final String PROBE_NO_AUDIO_SUPPORT = "NO_AUDIO_SUPPORT";

    public static final String AUDIT_AGGREGATE_PROVIDER = "AI_PROVIDER";
    public static final String AUDIT_AGGREGATE_BINDING = "AI_FEATURE_BINDING";
    public static final String AUDIT_CREATED = "CREATED";
    public static final String AUDIT_UPDATED = "UPDATED";
    public static final String AUDIT_DELETED = "DELETED";
    public static final String AUDIT_KEY_CHANGED = "api_key: changed";
    public static final String AUDIT_KEY_REVEALED = "KEY_REVEALED";

    public static final int PROBE_TIMEOUT_SECONDS = 20;
    public static final int MODEL_LIST_CAP = 300;
    public static final String PROBE_SYSTEM_PROMPT = "Reply with the single word OK.";
    public static final String PROBE_USER_PROMPT = "OK";
    public static final int PROBE_MAX_TOKENS = 16;
    /** A drawing takes 15 to 30 seconds on the gateways in use, well past a chat test. */
    public static final int PICTURE_PROBE_TIMEOUT_SECONDS = 90;
    public static final String PICTURE_PROBE_PROMPT = "A simple flat illustration of one green tree on a white background.";
    public static final String PICTURE_PROBE_SIZE = "1024x1024";
    public static final int AUDIO_PROBE_TIMEOUT_SECONDS = 60;
    public static final String AUDIO_PROBE_SYSTEM_PROMPT = "Write down exactly what the speaker says. Reply with the words only.";
    public static final String AUDIO_PROBE_USER_PROMPT = "What does the speaker say?";
    /** The bundled recording says "The library opens at nine o'clock."; each group needs one of its words heard. */
    public static final List<List<String>> AUDIO_PROBE_KEY_WORDS =
            List.of(List.of("library"), List.of("nine", "9"));

    private AiConfigConstants() {
    }
}
