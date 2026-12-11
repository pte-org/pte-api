package com.pte.assessment.internal.constant;

/** Path and roles of the AI-generation presets read (the active template's task types and counts). */
public final class GenerationPresetConstants {

    public static final String GENERATION_PRESETS_PATH = "/api/v1/question-generation/presets";

    /** The active template's CEFR mix, which the "full exam" preset spreads its questions over. */
    public static final String GENERATION_CEFR_MIX_PATH = GENERATION_PRESETS_PATH + "/cefr-mix";

    /** The platform bank authors (same roles as AI question generation) as a method-security expression. */
    public static final String GENERATION_PRESET_AUTHORITY =
            "hasAnyRole('PLATFORM_ADMIN','ACADEMIC_MANAGER','ACADEMIC_STAFF','PLATFORM_AUTHOR')";

    private GenerationPresetConstants() {
    }
}
