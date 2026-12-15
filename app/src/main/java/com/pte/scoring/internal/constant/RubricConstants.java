package com.pte.scoring.internal.constant;

import java.util.Set;

/** Error codes, limits and fixed vocabulary of the scoring rubric (Pearson Score Guide 2025). */
public final class RubricConstants {

    public static final String RUBRIC_TRAIT_MISSING = "RUBRIC_TRAIT_MISSING";
    public static final String RUBRIC_TRAIT_OUT_OF_RANGE = "RUBRIC_TRAIT_OUT_OF_RANGE";
    public static final String RUBRIC_TRAIT_UNKNOWN = "RUBRIC_TRAIT_UNKNOWN";
    public static final String RUBRIC_WORD_COUNT_INVALID = "RUBRIC_WORD_COUNT_INVALID";
    public static final String RUBRIC_FORM_BANDS_INVALID = "RUBRIC_FORM_BANDS_INVALID";
    public static final String RUBRIC_TASK_TYPE_UNKNOWN = "RUBRIC_TASK_TYPE_UNKNOWN";
    public static final String RUBRIC_TASK_TYPE_NOT_TRAIT_SCORED = "RUBRIC_TASK_TYPE_NOT_TRAIT_SCORED";

    public static final String RUBRIC_PARAMETERS_TOO_LARGE = "RUBRIC_PARAMETERS_TOO_LARGE";
    public static final String RUBRIC_PARAMETERS_MALFORMED = "RUBRIC_PARAMETERS_MALFORMED";
    public static final String RUBRIC_PARAMETERS_KEY_UNKNOWN = "RUBRIC_PARAMETERS_KEY_UNKNOWN";
    public static final String RUBRIC_PARAMETERS_STRUCTURE_MISMATCH = "RUBRIC_PARAMETERS_STRUCTURE_MISMATCH";
    public static final String RUBRIC_GATE_UNKNOWN = "RUBRIC_GATE_UNKNOWN";
    public static final String RUBRIC_AZURE_MAPPING_VERSION_INVALID = "RUBRIC_AZURE_MAPPING_VERSION_INVALID";
    public static final String RUBRIC_CATALOG_VERSION_INVALID = "RUBRIC_CATALOG_VERSION_INVALID";
    public static final String RUBRIC_VERSION_NOT_FOUND = "RUBRIC_VERSION_NOT_FOUND";
    public static final String RUBRIC_VERSION_NO_ACTIVE = "RUBRIC_VERSION_NO_ACTIVE";
    public static final String RUBRIC_VERSION_IMMUTABLE = "RUBRIC_VERSION_IMMUTABLE";
    public static final String RUBRIC_VERSION_STATUS_INVALID = "RUBRIC_VERSION_STATUS_INVALID";
    /** A concurrent draft or activation won the race (unique version number / single ACTIVE index). */
    public static final String RUBRIC_VERSION_CONCURRENT_CHANGE = "RUBRIC_VERSION_CONCURRENT_CHANGE";
    public static final String RUBRIC_VERSION_TASK_TYPE_MISSING = "RUBRIC_VERSION_TASK_TYPE_MISSING";
    /** A stored version's trait scales no longer match the code catalog; scoring with it would silently rescale. */
    public static final String RUBRIC_VERSION_SCALE_DRIFT = "RUBRIC_VERSION_SCALE_DRIFT";
    public static final String RUBRIC_REJECTION_REASON_INVALID = "RUBRIC_REJECTION_REASON_INVALID";
    /** Level texts must be one non-blank text per level of the trait's scale, within the length limit. */
    public static final String RUBRIC_LEVEL_TEXTS_INVALID = "RUBRIC_LEVEL_TEXTS_INVALID";
    /** Thresholds only for Azure traits and Repeat Sentence Content: one per level above 0, 0-100, ascending. */
    public static final String RUBRIC_LEVEL_THRESHOLDS_INVALID = "RUBRIC_LEVEL_THRESHOLDS_INVALID";

    /** Upper bound on trait entries accepted from any caller (simulator, examiner, stored JSON). */
    public static final int MAX_TRAIT_SCORE_ENTRIES = 16;
    /** Sample answers one public scoring request may carry, and its largest body. */
    public static final int MAX_PUBLISHED_ITEMS = 50;
    public static final int MAX_PUBLISHED_ITEMS_JSON_BYTES = 32768;
    public static final int MAX_AI_GAP_REASON_LENGTH = 500;

    public static final int MAX_TASK_TYPE_LENGTH = 128;
    public static final int DIFF_DIGEST_LENGTH = 64;
    public static final int ACTIVATION_MAX_ATTEMPTS = 2;
    public static final String RUBRIC_DIFF_UNAVAILABLE = "RUBRIC_DIFF_UNAVAILABLE";
    public static final String RUBRIC_DIFF_STALE = "RUBRIC_DIFF_STALE";
    public static final String RUBRIC_SELF_APPROVAL_FORBIDDEN = "RUBRIC_SELF_APPROVAL_FORBIDDEN";
    public static final int MAX_SIMULATION_JSON_BYTES = 65536;
    public static final String RUBRIC_TRAIT_COUNT_INVALID = "RUBRIC_TRAIT_COUNT_INVALID";
    public static final String RUBRIC_TEXT_METRICS_REQUIRED = "RUBRIC_TEXT_METRICS_REQUIRED";
    /** Upper bound on the serialized size of one rubric version's parameters. */
    public static final int MAX_PARAMETERS_JSON_BYTES = 131072;

    public static final int MAX_ITEM_SCORE = 100;
    /** A formula that is not one: unknown name, two operators in a row and so on. */
    public static final String ITEM_FORMULA_INVALID = "ITEM_FORMULA_INVALID";
    /** A task type scored against an answer key has no formula or rounding to choose. */
    public static final String ITEM_FORMULA_NOT_ALLOWED = "ITEM_FORMULA_NOT_ALLOWED";
    public static final String ITEM_FORMULA_DIVIDE_BY_ZERO = "ITEM_FORMULA_DIVIDE_BY_ZERO";
    public static final String ITEM_FORMULA_OUT_OF_RANGE = "ITEM_FORMULA_OUT_OF_RANGE";
    /** Above this many combinations of trait points only 0, 1, the middle and the maximum of each are tried. */
    public static final long MAX_FORMULA_CHECK_COMBINATIONS = 1_000_000;
    /** The longest prompt the check tries for a per-word trait; a longer one is covered when scoring. */
    public static final int MAX_CHECKED_WORD_COUNT = 150;

    public static final int CATALOG_VERSION = 1;
    public static final int MAX_REJECTION_REASON_LENGTH = 1000;

    /** Azure-to-Pearson band mapping tables that exist in code; a stored version must name one of them. */
    public static final int AZURE_BAND_MAPPING_VERSION_1 = 1;
    public static final Set<Integer> SUPPORTED_AZURE_BAND_MAPPING_VERSIONS = Set.of(AZURE_BAND_MAPPING_VERSION_1);
    public static final String AZURE_MAPPING_UNCALIBRATED_LABEL = "chưa hiệu chỉnh với dữ liệu người chấm";
    /** How the Azure scores feed Pronunciation, shown next to the mapping table. */
    public static final String AZURE_PRONUNCIATION_INPUT_VI = "Phát âm = điểm accuracy (0-100) của Azure.";
    /** How the Azure scores feed Oral Fluency: one rule for every speaking task type, whether prosody exists or not. */
    public static final String AZURE_ORAL_FLUENCY_INPUT_VI = "Độ trôi chảy = trung bình fluency và prosody (0-100) "
            + "của Azure; khi Azure không trả prosody thì chỉ dùng fluency.";

    /**
     * Keys of the JSON stored in {@code scoring_rubric_versions.parameters}:
     * {"azureBandMappingVersion":1,"taskTypes":{"&lt;TASK_TYPE&gt;":{"traitScales":{..},
     * "formBands":null|[{"minWords":..,"maxWords":..,"band":..}],"gateEnabled":{..}}}}. traitScales stores each
     * trait's maximum as a positive integer, or "PER_WORD" for a per-word scale, so a later catalog change to a scale
     * is detected instead of silently rescaling an old version. The V32 seed, the codec and the validator share this
     * shape. A task type may also carry levelTexts, levelThresholds, itemFormula and itemRounding.
     */
    public static final String PARAM_AZURE_BAND_MAPPING_VERSION = "azureBandMappingVersion";
    public static final String PARAM_TASK_TYPES = "taskTypes";
    /** No longer read or written; versions saved before 2026-12-13 still carry it. */
    public static final String PARAM_TRAIT_WEIGHTS = "traitWeights";
    public static final String PARAM_TRAIT_SCALES = "traitScales";
    /** The traitScales value of a per-word scale (Read Aloud Content). */
    public static final String PARAM_SCALE_PER_WORD = "PER_WORD";
    public static final String PARAM_FORM_BANDS = "formBands";
    public static final String PARAM_GATE_ENABLED = "gateEnabled";
    public static final String PARAM_BAND_MIN_WORDS = "minWords";
    public static final String PARAM_BAND_MAX_WORDS = "maxWords";
    public static final String PARAM_BAND_SCORE = "band";
    /** Optional: trait -> text of level 0..N, written only for traits whose texts differ from the catalog. */
    public static final String PARAM_LEVEL_TEXTS = "levelTexts";
    /** Optional: trait -> threshold of level 1..N (Azure score or % of words in sequence), only when changed. */
    public static final String PARAM_LEVEL_THRESHOLDS = "levelThresholds";
    /** Optional: the blocks of the task type's own item score formula; absent means the default formula. */
    public static final String PARAM_ITEM_FORMULA = "itemFormula";
    /** Optional: how the item score is rounded, written only when not HALF_UP. */
    public static final String PARAM_ITEM_ROUNDING = "itemRounding";
    public static final int MIN_LEVEL_COUNT = 2;
    public static final int MAX_LEVEL_COUNT = 11;
    public static final int MAX_LEVEL_TEXT_LENGTH = 1000;
    public static final int MAX_LEVEL_THRESHOLD = 100;

    public static final String RUBRIC_API_PATH = "/api/v1/scoring-rubrics";

    public static final String SKILL_SPEAKING = "SPEAKING";
    public static final String SKILL_WRITING = "WRITING";
    public static final String SKILL_READING = "READING";
    public static final String SKILL_LISTENING = "LISTENING";

    public static final String OBJECTIVE_CORRECT_INCORRECT = "CORRECT_INCORRECT";
    public static final String OBJECTIVE_PLUS_MINUS_FLOOR_ZERO = "PLUS_MINUS_FLOOR_ZERO";
    public static final String OBJECTIVE_ADJACENT_PAIRS = "ADJACENT_PAIRS";
    public static final String OBJECTIVE_PER_BLANK = "PER_BLANK";
    public static final String OBJECTIVE_LCS_WORDS = "LCS_WORDS";

    public static final String RUBRIC_AUDIT_AGGREGATE = "RubricVersion";
    public static final String RUBRIC_AUDIT_SUBMIT_SUMMARY = "Rubric version submitted";
    public static final String RUBRIC_AUDIT_REJECT_SUMMARY = "Rubric version rejected";
    public static final String RUBRIC_AUDIT_ACTIVATE_SUMMARY = "Rubric version activated";
    public static final String RUBRIC_AUDIT_SUBMIT = "RUBRIC_SUBMIT";
    public static final String RUBRIC_AUDIT_REJECT = "RUBRIC_REJECT";
    public static final String RUBRIC_AUDIT_ACTIVATE = "RUBRIC_ACTIVATE";

    private RubricConstants() {
    }
}
