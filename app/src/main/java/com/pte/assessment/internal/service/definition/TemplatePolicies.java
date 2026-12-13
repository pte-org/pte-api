package com.pte.assessment.internal.service.definition;

import com.pte.assessment.domain.enums.TemplatePolicy;
import com.pte.assessment.internal.constant.ExamDefinitionConstants;
import com.pte.assessment.internal.exception.ExamDefinitionValidationException;

import java.util.Locale;

/** Reads the template policy an admin request names. */
final class TemplatePolicies {

    private TemplatePolicies() {
    }

    /** Admin templates are platform templates, which must hold the whole catalog; CUSTOM is host-only. */
    static TemplatePolicy platform(String raw) {
        TemplatePolicy policy = parse(raw);
        if (policy == TemplatePolicy.CUSTOM) {
            throw new ExamDefinitionValidationException(ExamDefinitionConstants.PLATFORM_TEMPLATE_POLICY_NOT_CUSTOM);
        }
        return policy;
    }

    static TemplatePolicy parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return TemplatePolicy.STANDARD_PTE;
        }
        try {
            return TemplatePolicy.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ExamDefinitionValidationException(ExamDefinitionConstants.UNKNOWN_TEMPLATE_POLICY + raw);
        }
    }
}
