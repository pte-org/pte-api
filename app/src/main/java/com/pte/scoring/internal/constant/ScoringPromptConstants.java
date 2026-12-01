package com.pte.scoring.internal.constant;

/** Wording of the scoring-prompt documents shown on the AI admin pages (the web page localizes by section id). */
public final class ScoringPromptConstants {

    public static final String CATEGORY_SCORING = "SCORING";

    /** Feedback language codes the practice app sends, and the names the model is told. */
    public static final String FEEDBACK_LANGUAGE_VI = "vi";
    public static final String FEEDBACK_LANGUAGE_EN = "en";
    public static final String FEEDBACK_LANGUAGE_VI_NAME = "Vietnamese";
    public static final String FEEDBACK_LANGUAGE_EN_NAME = "English";
    /** Added after the system prompt; it wins over any language the stored prompt names. */
    public static final String FEEDBACK_LANGUAGE_RULE = "Language of the feedback: write \"feedback\", every "
            + "\"tips\" entry and every traitRationales reason in %s, whatever language is named above. Keep each "
            + "evidence quote exactly as the candidate said or wrote it, and keep the transcript verbatim.";

    public static final String SECTION_ROLE_ID = "role";
    public static final String SECTION_ROLE_TITLE = "Role sent to the AI";
    public static final String SECTION_LEVELS_ID = "levels";
    public static final String SECTION_LEVELS_TITLE = "Level descriptions sent to the AI";
    public static final String SECTION_NOTES_ID = "notes";
    public static final String SECTION_NOTES_TITLE = "What the AI is told not to score";
    public static final String SECTION_GUARD_ID = "guard";
    public static final String SECTION_GUARD_TITLE = "Protection against instructions in the answer";
    public static final String SECTION_LISTEN_ID = "listen";
    public static final String SECTION_LISTEN_TITLE = "How to listen and transcribe";
    public static final String SECTION_FEEDBACK_ID = "feedback";
    public static final String SECTION_FEEDBACK_TITLE = "Feedback for the student";
    /** Practice speaking prompts (the model hears the recording) are stored as this prefix plus the task type. */
    public static final String PRACTICE_AUDIO_KEY_PREFIX = "PRACTICE_AUDIO_";
    public static final String ENGINE_MODEL_AUDIO = "AI_AUDIO";
    public static final String SECTION_REFERENCE_ID = "reference";
    public static final String SECTION_REFERENCE_TITLE = "Reference only, not sent to the AI";

    public static final String ENGINE_GEMINI = "GEMINI";
    public static final String ENGINE_AZURE = "AZURE";
    public static final String ENGINE_CODE = "CODE";


    private ScoringPromptConstants() {
    }
}
