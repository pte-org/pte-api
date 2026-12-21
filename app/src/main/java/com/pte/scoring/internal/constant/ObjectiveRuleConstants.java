package com.pte.scoring.internal.constant;

/**
 * Answer-key rule policy: the stored parameter keys, limits, error code, and the vi/en phrases its description is
 * built from. Descriptions state the item score as the 0-100% the objective scorers compute, not as points.
 */
public final class ObjectiveRuleConstants {

    /** A task type's policy key in a rubric version's parameters. */
    public static final String PARAM_OBJECTIVE_RULE = "objectiveRule";
    public static final String RUBRIC_OBJECTIVE_RULE_INVALID = "RUBRIC_OBJECTIVE_RULE_INVALID";

    public static final int FULL_SCORE = 100;
    public static final int DEFAULT_WRONG_PENALTY = 1;
    public static final int MAX_WRONG_PENALTY = 5;

    /** Placeholder of the penalty in the descriptions below. */
    public static final String PENALTY_TOKEN = "{penalty}";
    /** Placeholders of the single-choice scores. */
    public static final String RIGHT_TOKEN = "{right}";
    public static final String WRONG_TOKEN = "{wrong}";

    public static final String SINGLE_CHOICE_VI = "Chọn đúng đáp án được 100%; chọn sai hoặc bỏ trống được 0%.";
    public static final String SINGLE_CHOICE_EN = "The right option scores 100%; a wrong or missing answer scores 0%.";
    public static final String SINGLE_CHOICE_RIGHT_VI = "Chọn đúng đáp án được {right}%; chọn sai hoặc bỏ trống được 0%.";
    public static final String SINGLE_CHOICE_RIGHT_EN =
            "The right option scores {right}%; a wrong or missing answer scores 0%.";
    public static final String SINGLE_CHOICE_SCORES_VI =
            "Chọn đúng đáp án được {right}%; chọn sai được {wrong}%; bỏ trống được 0%.";
    public static final String SINGLE_CHOICE_SCORES_EN =
            "The right option scores {right}%; a wrong one {wrong}%; a missing answer 0%.";

    public static final String CHOICES_PENALTY_ONE_VI =
            "Điểm câu = (số lựa chọn đúng − số lựa chọn sai) ÷ số đáp án đúng × 100%, không thấp hơn 0%.";
    public static final String CHOICES_PENALTY_ONE_EN =
            "Item score = (right choices − wrong choices) ÷ right answers × 100%, never below 0%.";
    public static final String CHOICES_PENALTY_VI = "Điểm câu = (số lựa chọn đúng − {penalty} × số lựa chọn sai)"
            + " ÷ số đáp án đúng × 100%, không thấp hơn 0%.";
    public static final String CHOICES_PENALTY_EN =
            "Item score = (right choices − {penalty} × wrong choices) ÷ right answers × 100%, never below 0%.";
    public static final String CHOICES_NO_PENALTY_VI =
            "Điểm câu = số lựa chọn đúng ÷ số đáp án đúng × 100%; chọn sai không bị trừ.";
    public static final String CHOICES_NO_PENALTY_EN =
            "Item score = right choices ÷ right answers × 100%; a wrong choice costs nothing.";
    public static final String CHOICES_ALL_VI =
            "Chọn đủ mọi đáp án đúng và không chọn sai được 100%; còn lại được 0%.";
    public static final String CHOICES_ALL_EN = "Every right answer and no wrong one scores 100%; anything else 0%.";

    public static final String WORDS_PENALTY_ONE_VI =
            "Điểm câu = (số từ chọn đúng − số từ chọn sai) ÷ số từ sai cần tìm × 100%, không thấp hơn 0%.";
    public static final String WORDS_PENALTY_ONE_EN =
            "Item score = (right words − wrong words) ÷ words to find × 100%, never below 0%.";
    public static final String WORDS_PENALTY_VI = "Điểm câu = (số từ chọn đúng − {penalty} × số từ chọn sai)"
            + " ÷ số từ sai cần tìm × 100%, không thấp hơn 0%.";
    public static final String WORDS_PENALTY_EN =
            "Item score = (right words − {penalty} × wrong words) ÷ words to find × 100%, never below 0%.";
    public static final String WORDS_NO_PENALTY_VI =
            "Điểm câu = số từ chọn đúng ÷ số từ sai cần tìm × 100%; chọn nhầm không bị trừ.";
    public static final String WORDS_NO_PENALTY_EN =
            "Item score = right words ÷ words to find × 100%; a wrong pick costs nothing.";
    public static final String WORDS_ALL_VI = "Chọn đủ mọi từ sai cần tìm và không chọn nhầm được 100%; còn lại được 0%.";
    public static final String WORDS_ALL_EN = "Every word to find and no other word scores 100%; anything else 0%.";

    public static final String ORDER_PAIRS_VI = "Điểm câu = số cặp đoạn liền kề đúng thứ tự ÷ (số đoạn − 1) × 100%.";
    public static final String ORDER_PAIRS_EN =
            "Item score = adjacent paragraph pairs in the right order ÷ (paragraphs − 1) × 100%.";
    public static final String ORDER_POSITIONS_VI = "Điểm câu = số đoạn đặt đúng vị trí ÷ số đoạn × 100%.";
    public static final String ORDER_POSITIONS_EN = "Item score = paragraphs in their right position ÷ paragraphs × 100%.";
    public static final String ORDER_ALL_VI = "Sắp đúng toàn bộ thứ tự được 100%; còn lại được 0%.";
    public static final String ORDER_ALL_EN = "The whole order right scores 100%; anything else 0%.";

    public static final String GAPS_PARTIAL_VI = "Điểm câu = số ô điền đúng ÷ tổng số ô × 100%";
    public static final String GAPS_PARTIAL_EN = "Item score = right gaps ÷ gaps × 100%";
    public static final String GAPS_ALL_VI = "Điền đúng tất cả các ô được 100%; còn lại được 0%";
    public static final String GAPS_ALL_EN = "Every gap right scores 100%; anything else 0%";
    public static final String TYPED_IGNORE_CASE_VI = "; không phân biệt chữ hoa, chữ thường và khoảng trắng thừa";
    public static final String TYPED_IGNORE_CASE_EN = "; capitals and extra spaces are ignored";
    public static final String TYPED_MATCH_CASE_VI = "; phân biệt chữ hoa, chữ thường, bỏ qua khoảng trắng thừa";
    public static final String TYPED_MATCH_CASE_EN = "; capitals count, extra spaces are ignored";

    public static final String DICTATION_IN_ORDER_VI =
            "Điểm câu = số từ của câu gốc được viết đúng và đúng thứ tự ÷ số từ của câu gốc × 100%";
    public static final String DICTATION_IN_ORDER_EN =
            "Item score = reference words written right and in order ÷ reference words × 100%";
    public static final String DICTATION_ANY_ORDER_VI =
            "Điểm câu = số từ của câu gốc được viết đúng (không cần đúng thứ tự) ÷ số từ của câu gốc × 100%";
    public static final String DICTATION_ANY_ORDER_EN =
            "Item score = reference words written right, in any order ÷ reference words × 100%";
    public static final String DICTATION_IGNORE_CASE_VI = "; không phân biệt chữ hoa, chữ thường và bỏ qua dấu câu";
    public static final String DICTATION_IGNORE_CASE_EN = "; capitals and punctuation are ignored";
    public static final String DICTATION_MATCH_CASE_VI = "; phân biệt chữ hoa, chữ thường và bỏ qua dấu câu";
    public static final String DICTATION_MATCH_CASE_EN = "; capitals count, punctuation is ignored";

    public static final String SENTENCE_END = ".";

    private ObjectiveRuleConstants() {
    }
}
