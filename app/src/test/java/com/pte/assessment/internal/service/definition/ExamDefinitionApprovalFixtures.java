package com.pte.assessment.internal.service.definition;

import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.ExamDefinitionItem;
import com.pte.assessment.domain.enums.ExamDefinitionStatus;
import com.pte.assessment.domain.enums.ScoringMethod;
import com.pte.assessment.domain.enums.TemplatePolicy;
import com.pte.itembank.TaskRuntimeProfileDescriptor;
import com.pte.shared.security.CurrentUser;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Test-only builders for platform exam definitions that pass the activation readiness checks. */
final class ExamDefinitionApprovalFixtures {

    static final UUID AUTHOR = UUID.randomUUID();

    private ExamDefinitionApprovalFixtures() {
    }

    static CurrentUser academicManager() {
        return new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
    }

    static CurrentUser platformAdmin(UUID userId) {
        return new CurrentUser(userId, null, List.of("PLATFORM_ADMIN"));
    }

    /** A platform (tenant-less) CUSTOM-policy template with four balanced items, written by {@link #AUTHOR}. */
    static ExamDefinition platformTemplate(ExamDefinitionStatus status) {
        ExamDefinition template = new ExamDefinition();
        template.setReadingSeconds(1800);
        template.setListeningSeconds(1800);
        template.setPublicId(UUID.randomUUID());
        template.setCode("PLATFORM_DEFAULT");
        template.setVersion(2);
        template.setName("Platform default");
        template.setStatus(status);
        template.setTemplatePolicy(TemplatePolicy.CUSTOM);
        template.setAuthorUserPublicId(AUTHOR);
        template.addItem(item("CUSTOM_A", 0, "SPEAKING", "100", "0", "0", "0"));
        template.addItem(item("CUSTOM_B", 1, "WRITING", "0", "100", "0", "0"));
        template.addItem(item("CUSTOM_C", 2, "READING", "0", "0", "100", "0"));
        template.addItem(item("CUSTOM_D", 3, "LISTENING", "0", "0", "0", "100"));
        return template;
    }

    private static ExamDefinitionItem item(String taskType, int sequence, String section, String speaking,
            String writing, String reading, String listening) {
        ExamDefinitionItem item = new ExamDefinitionItem();
        item.setTaskType(taskType);
        item.setSection(section);
        item.setSequence(sequence);
        item.setMinCount(1);
        item.setMaxCount(2);
        item.setPrepSeconds(0);
        item.setResponseSeconds(30);
        item.setScoringMethod(ScoringMethod.AI_SPEECH);
        item.setSpeakingWeight(new BigDecimal(speaking));
        item.setWritingWeight(new BigDecimal(writing));
        item.setReadingWeight(new BigDecimal(reading));
        item.setListeningWeight(new BigDecimal(listening));
        item.setOverallWeight(new BigDecimal("25"));
        item.pinRuntimeProfile(new TaskRuntimeProfileDescriptor(taskType, "PROFILE", 1, "BEHAVIOR", "RENDERER", 1,
                "AI_SPEECH", 1, List.of(), "ACTIVE"));
        return item;
    }
}
