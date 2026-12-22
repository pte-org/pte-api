package com.pte.scoring.internal.constant;

/**
 * Answer-key rule policy: the stored parameter keys, limits, error code, and the vi/en phrases its description is
 * built from. Descriptions state the item score in points on the 0-100 item scale the objective scorers compute.
 */
public final class ObjectiveRuleConstants {

    /** A task type's policy key in a rubric version's parameters. */
    public static final String PARAM_OBJECTIVE_RULE = "objectiveRule";
    public static final String RUBRIC_OBJECTIVE_RULE_INVALID = "RUBRIC_OBJECTIVE_RULE_INVALID";

    public static final int FULL_SCORE = 100;
    /** Decimals a choice's points may have ({@code 12.5} or {@code 33.33}). */
    public static final int MAX_POINT_DECIMALS = 2;
    /** The key an older version stored the penalty under, in right selections taken off (1 = 100 points). */
    public static final String LEGACY_WRONG_PENALTY_KEY = "wrongPenalty";

    /** Placeholders of the single-choice scores and of the points of a right and a wrong unit. */
    public static final String RIGHT_TOKEN = "{right}";
    public static final String WRONG_TOKEN = "{wrong}";

    public static final String SINGLE_CHOICE_VI = "Chọn đúng đáp án được 100 điểm; chọn sai hoặc bỏ trống được 0 điểm.";
    public static final String SINGLE_CHOICE_EN = "The right option scores 100 points; a wrong or missing answer scores 0 points.";
    public static final String SINGLE_CHOICE_RIGHT_VI = "Chọn đúng đáp án được {right} điểm; chọn sai hoặc bỏ trống được 0 điểm.";
    public static final String SINGLE_CHOICE_RIGHT_EN =
            "The right option scores {right} points; a wrong or missing answer scores 0 points.";
    public static final String SINGLE_CHOICE_SCORES_VI =
            "Chọn đúng đáp án được {right} điểm; chọn sai được {wrong} điểm; bỏ trống được 0 điểm.";
    public static final String SINGLE_CHOICE_SCORES_EN =
            "The right option scores {right} points; a wrong one {wrong} points; a missing answer 0 points.";

    public static final String CHOICES_PENALTY_VI = "Điểm câu = ({right} × số lựa chọn đúng − {wrong} × số lựa chọn sai)"
            + " ÷ số đáp án đúng, không thấp hơn 0.";
    public static final String CHOICES_PENALTY_EN = "Item score = ({right} × right choices − {wrong} × wrong choices)"
            + " ÷ right answers, never below 0.";
    public static final String CHOICES_NO_PENALTY_VI =
            "Điểm câu = {right} × số lựa chọn đúng ÷ số đáp án đúng; chọn sai không bị trừ.";
    public static final String CHOICES_NO_PENALTY_EN =
            "Item score = {right} × right choices ÷ right answers; a wrong choice costs nothing.";
    public static final String CHOICES_ALL_VI =
            "Chọn đủ mọi đáp án đúng và không chọn sai được 100 điểm; còn lại được 0 điểm.";
    public static final String CHOICES_ALL_EN =
            "Every right answer and no wrong one scores 100 points; anything else 0 points.";

    public static final String WORDS_PENALTY_VI = "Điểm câu = ({right} × số từ chọn đúng − {wrong} × số từ chọn nhầm)"
            + " ÷ số từ sai cần tìm, không thấp hơn 0.";
    public static final String WORDS_PENALTY_EN = "Item score = ({right} × right words − {wrong} × wrong picks)"
            + " ÷ words to find, never below 0.";
    public static final String WORDS_NO_PENALTY_VI =
            "Điểm câu = {right} × số từ chọn đúng ÷ số từ sai cần tìm; chọn nhầm không bị trừ.";
    public static final String WORDS_NO_PENALTY_EN =
            "Item score = {right} × right words ÷ words to find; a wrong pick costs nothing.";
    public static final String WORDS_ALL_VI =
            "Chọn đủ mọi từ sai cần tìm và không chọn nhầm được 100 điểm; còn lại được 0 điểm.";
    public static final String WORDS_ALL_EN = "Every word to find and no other word scores 100 points; anything else 0 points.";

    public static final String ORDER_PAIRS_VI =
            "Điểm câu = {right} × số cặp đoạn liền kề đúng thứ tự ÷ (số đoạn − 1).";
    public static final String ORDER_PAIRS_EN =
            "Item score = {right} × adjacent pairs in the right order ÷ (paragraphs − 1).";

    public static final String GAPS_PARTIAL_VI = "Điểm câu = {right} × số ô điền đúng ÷ tổng số ô";
    public static final String GAPS_PARTIAL_EN = "Item score = {right} × right gaps ÷ gaps";
    public static final String GAPS_ALL_VI = "Điền đúng tất cả các ô được 100 điểm; còn lại được 0 điểm";
    public static final String GAPS_ALL_EN = "Every gap right scores 100 points; anything else 0 points";
    public static final String TYPED_IGNORE_CASE_VI = "; không phân biệt chữ hoa, chữ thường và khoảng trắng thừa";
    public static final String TYPED_IGNORE_CASE_EN = "; capitals and extra spaces are ignored";
    public static final String TYPED_MATCH_CASE_VI = "; phân biệt chữ hoa, chữ thường, bỏ qua khoảng trắng thừa";
    public static final String TYPED_MATCH_CASE_EN = "; capitals count, extra spaces are ignored";

    public static final String DICTATION_IN_ORDER_VI =
            "Điểm câu = {right} × số từ của câu gốc được viết đúng và đúng thứ tự ÷ số từ của câu gốc";
    public static final String DICTATION_IN_ORDER_EN =
            "Item score = {right} × reference words written right and in order ÷ reference words";
    public static final String DICTATION_ANY_ORDER_VI =
            "Điểm câu = {right} × số từ của câu gốc được viết đúng (không cần đúng thứ tự) ÷ số từ của câu gốc";
    public static final String DICTATION_ANY_ORDER_EN =
            "Item score = {right} × reference words written right, in any order ÷ reference words";
    public static final String DICTATION_IGNORE_CASE_VI = "; không phân biệt chữ hoa, chữ thường và bỏ qua dấu câu";
    public static final String DICTATION_IGNORE_CASE_EN = "; capitals and punctuation are ignored";
    public static final String DICTATION_MATCH_CASE_VI = "; phân biệt chữ hoa, chữ thường và bỏ qua dấu câu";
    public static final String DICTATION_MATCH_CASE_EN = "; capitals count, punctuation is ignored";

    /** How a partly right answer rounds, added to the rule of every family that can give part of an item. */
    public static final String ROUNDING_HALF_UP_VI = "; làm tròn nửa lên";
    public static final String ROUNDING_HALF_UP_EN = "; rounded half up";
    public static final String ROUNDING_HALF_DOWN_VI = "; làm tròn nửa xuống";
    public static final String ROUNDING_HALF_DOWN_EN = "; rounded half down";

    public static final String SENTENCE_END = ".";

    private ObjectiveRuleConstants() {
    }
}
