package com.pte.billing.internal.constant;

/** Error codes and validation messages of the organization application questions and their answers. */
public final class ApplicationQuestionConstants {

    public static final String APPLICATION_QUESTION_AGGREGATE = "APPLICATION_QUESTION";
    public static final String APPLICATION_QUESTION_NOT_FOUND = "APPLICATION_QUESTION_NOT_FOUND";
    public static final String APPLICATION_QUESTION_INVALID = "APPLICATION_QUESTION_INVALID";
    public static final String APPLICATION_QUESTION_LIMIT_REACHED = "APPLICATION_QUESTION_LIMIT_REACHED";
    public static final int MAX_ACTIVE_APPLICATION_QUESTIONS = 10;
    public static final String APPLICATION_QUESTION_LIMIT_MESSAGE = "At most 10 application questions can be active at once";
    public static final String APPLICATION_QUESTION_RANGE_MESSAGE = "The minimum must not be greater than the maximum";
    public static final String APPLICATION_QUESTION_RANGE_ONLY_NUMBER_MESSAGE = "Only a number question can have a minimum or maximum";
    public static final String APPLICATION_QUESTION_CREATED_SUMMARY = "Created application question";
    public static final String APPLICATION_QUESTION_UPDATED_SUMMARY = "Updated application question";
    public static final String APPLICATION_QUESTION_MOVED_SUMMARY = "Reordered application question";
    public static final String APPLICATION_QUESTION_DELETED_SUMMARY = "Deleted application question";
    public static final String AUDIT_APPLICATION_QUESTION_CREATE = "CREATE_APPLICATION_QUESTION";
    public static final String AUDIT_APPLICATION_QUESTION_UPDATE = "UPDATE_APPLICATION_QUESTION";
    public static final String AUDIT_APPLICATION_QUESTION_MOVE = "MOVE_APPLICATION_QUESTION";
    public static final String AUDIT_APPLICATION_QUESTION_DELETE = "DELETE_APPLICATION_QUESTION";
    public static final String QUESTION_PROMPT_VI_REQUIRED = "Vietnamese question text is required";
    public static final String QUESTION_PROMPT_EN_REQUIRED = "English question text is required";
    public static final String QUESTION_PROMPT_MAX = "Question text must be at most 500 characters";
    public static final String OPTION_LABEL_REQUIRED = "Every option needs a label in both languages";
    public static final String OPTION_LABEL_MAX = "An option label must be at most 80 characters";
    public static final String OPTION_VALUE_INVALID = "An option value may only use letters, digits, dot, dash and underscore (up to 40)";
    public static final String OPTIONS_COUNT_MESSAGE = "A single-choice question needs between 2 and 10 options";
    public static final String OPTION_DUPLICATE_MESSAGE = "Two options share the same value";
    public static final int OPTIONS_MIN = 2;
    public static final int OPTIONS_MAX = 10;
    public static final int OPTION_VALUE_GENERATED_LENGTH = 8;
    public static final String ANSWER_REASON_INVALID_CHOICE = "INVALID_CHOICE";
    public static final String QUESTION_TYPE_REQUIRED = "Question type is required";
    public static final String QUESTION_DIRECTION_REQUIRED = "Direction is required";

    public static final String QUESTION_ID_REQUIRED = "Question id is required";
    public static final String APPLICATION_ANSWER_INVALID = "APPLICATION_ANSWER_INVALID";
    public static final String ANSWER_REASON_REQUIRED = "REQUIRED";
    public static final String ANSWER_REASON_TOO_LONG = "TOO_LONG";
    public static final String ANSWER_REASON_NOT_A_NUMBER = "NOT_A_NUMBER";
    public static final String ANSWER_REASON_OUT_OF_RANGE = "OUT_OF_RANGE";
    public static final String ANSWER_REASON_INVALID_YEAR = "INVALID_YEAR";
    public static final String ANSWER_REASON_INVALID_URL = "INVALID_URL";
    public static final String ANSWER_REASON_UNKNOWN_QUESTION = "UNKNOWN_QUESTION";
    public static final String ANSWER_FIELD_QUESTION_ID = "questionId";
    public static final String ANSWER_FIELD_REASON = "reason";
    public static final int ANSWER_TEXT_MAX = 500;
    public static final int ANSWER_LONG_TEXT_MAX = 2000;
    public static final int ANSWER_URL_MAX = 500;
    public static final int ANSWER_MIN_YEAR = 1900;
    public static final int ANSWERS_MAX = 20;
    public static final String ANSWER_VALUE_MAX = "Answer must be at most 2000 characters";
    public static final String ANSWERS_TOO_MANY = "Too many answers";

    private ApplicationQuestionConstants() {
    }
}
