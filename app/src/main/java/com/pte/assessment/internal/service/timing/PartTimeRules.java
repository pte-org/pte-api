package com.pte.assessment.internal.service.timing;

import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.ExamDefinitionItem;
import com.pte.assessment.internal.constant.ExamDefinitionConstants;
import com.pte.assessment.internal.exception.ExamDefinitionValidationException;

import java.util.ArrayList;
import java.util.List;

/**
 * Reading and Listening are timed as whole parts. A template that has questions in either part must say how long that
 * part lasts before it can be activated; there is no upper bound, the author decides.
 */
public final class PartTimeRules {

    private static final String READING = "READING";
    private static final String LISTENING = "LISTENING";

    private PartTimeRules() {
    }

    public static void requireForActivation(ExamDefinition template) {
        List<String> missing = new ArrayList<>();
        if (hasSection(template, READING) && template.getReadingSeconds() == null) {
            missing.add(ExamDefinitionConstants.TIME_FRAME_PART_READING);
        }
        if (hasSection(template, LISTENING) && template.getListeningSeconds() == null) {
            missing.add(ExamDefinitionConstants.TIME_FRAME_PART_LISTENING);
        }
        if (!missing.isEmpty()) {
            throw new ExamDefinitionValidationException(
                    ExamDefinitionConstants.PART_TIME_REQUIRED + String.join(", ", missing));
        }
    }

    /** Copies the part times a save request carries; a time it leaves out keeps the template's current value. */
    public static void apply(ExamDefinition template, Integer readingSeconds, Integer listeningSeconds) {
        if (readingSeconds != null) {
            template.setReadingSeconds(readingSeconds);
        }
        if (listeningSeconds != null) {
            template.setListeningSeconds(listeningSeconds);
        }
    }

    private static boolean hasSection(ExamDefinition template, String section) {
        return template.getItems().stream().map(ExamDefinitionItem::getSection).anyMatch(section::equals);
    }
}
