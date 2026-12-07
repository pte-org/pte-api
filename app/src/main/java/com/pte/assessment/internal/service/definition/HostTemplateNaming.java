package com.pte.assessment.internal.service.definition;

import java.util.UUID;

/** Codes and copy names of host templates. */
final class HostTemplateNaming {

    private static final String CODE_PREFIX = "HOST_";
    private static final String COPY_SUFFIX = " (copy)";
    /** Matches the limit on {@code CreateHostExamTemplateRequest.name}. */
    private static final int MAX_NAME_LENGTH = 255;

    private HostTemplateNaming() {
    }

    /** A new template family's code: the tenant's prefix and a random part. */
    static String newCode(UUID tenantId) {
        String tenant = tenantId.toString().replace("-", "").substring(0, 8);
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return CODE_PREFIX + tenant + "_" + random;
    }

    /** The source's name with " (copy)", cut so the result still fits the name column. */
    static String copyName(String sourceName) {
        String base = sourceName.length() + COPY_SUFFIX.length() > MAX_NAME_LENGTH
                ? sourceName.substring(0, MAX_NAME_LENGTH - COPY_SUFFIX.length())
                : sourceName;
        return base + COPY_SUFFIX;
    }
}
