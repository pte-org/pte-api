package com.pte.itembank.internal.generation.prompt.version;

import com.pte.itembank.internal.generation.prompt.version.checklist.ChecklistRows;

import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.PromptContentCodec;
import com.pte.itembank.internal.generation.prompt.PromptTextAssembler;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptTestInfo;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptVersionResponse;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptVersionSummary;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Turns a stored version into what the API returns. */
@Component
class PromptVersionMapper {

    private static final String CRITERIA_HEADING = "Review criteria";

    private final PromptContentCodec codec;
    private final PromptUserNames names;

    PromptVersionMapper(PromptContentCodec codec, PromptUserNames names) {
        this.codec = codec;
        this.names = names;
    }

    PromptVersionResponse toResponse(AiPromptVersion version) {
        // A split prompt shows only what an editor may change; the system sections never leave the server.
        PromptContent content = PromptSections.expertView(version.getKind(), version.getPromptKey(),
                codec.read(version.getContent()));
        boolean titled = version.getKind() == AiPromptKind.GENERATOR || version.getKind() == AiPromptKind.SHARED;
        List<PromptChecklistRow> checklist = checklist(version);
        String assembled = (titled ? PromptTextAssembler.assemble(content)
                : PromptTextAssembler.assembleWithoutTitle(content)) + criteriaText(checklist);
        return new PromptVersionResponse(version.getPublicId(), PromptCategories.categoryOf(version.getKind()),
                version.getPromptKey(), version.getVersionNo(), version.getStatus().name(), content, assembled,
                PromptTextAssembler.placeholdersOf(assembled), names.nameOf(version.getAuthorUserPublicId()),
                version.getAuthorUserPublicId(), names.nameOf(version.getApproverUserPublicId()),
                version.getRejectionReason(), version.getCreatedAt(), version.getSubmittedAt(),
                version.getDecidedAt(), version.getActivatedAt(), version.getLockVersion(), testInfo(version),
                usage(version.getKind(), version.getPromptKey(), content), checklist);
    }

    PromptVersionSummary toSummary(AiPromptVersion version) {
        return new PromptVersionSummary(version.getPublicId(), version.getVersionNo(), version.getStatus().name(),
                names.nameOf(version.getAuthorUserPublicId()), names.nameOf(version.getApproverUserPublicId()),
                version.getCreatedAt(), version.getSubmittedAt(), version.getActivatedAt(),
                version.hasPassingTest());
    }

    /** The criteria as the Changes and History tabs compare them: one "name: question" line each, without keys. */
    private static String criteriaText(List<PromptChecklistRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder("\n\n## ").append(CRITERIA_HEADING).append('\n');
        rows.forEach(row -> text.append("- ").append(row.name()).append(": ").append(row.question()).append('\n'));
        return text.toString().stripTrailing();
    }

    /** The reviewer's criteria, empty when an editor removed them all; null for a prompt that has none to edit. */
    private List<PromptChecklistRow> checklist(AiPromptVersion version) {
        return version.getKind() == AiPromptKind.REVIEWER && PromptSections.split(version.getKind(), version.getPromptKey())
                ? ChecklistRows.rows(codec.read(version.getContent())) : null;
    }

    private static Map<String, String> usage(AiPromptKind kind, String promptKey, PromptContent content) {
        if (!PromptSections.split(kind, promptKey)) {
            return Map.of();
        }
        Map<String, String> usage = new LinkedHashMap<>();
        if (kind == AiPromptKind.REVIEWER) {
            usage.put(ChecklistRows.SECTION_ID, PromptSections.USAGE_REVIEW);
        }
        content.sections().forEach(section -> usage.put(section.id(), PromptSections.usage(kind, section.id())));
        return usage;
    }

    private PromptTestInfo testInfo(AiPromptVersion version) {
        if (version.getTestedAt() == null) {
            return null;
        }
        return new PromptTestInfo(Boolean.TRUE.equals(version.getTestPassed()),
                version.getContentHash().equals(version.getTestedContentHash()), version.getTestNote(),
                version.getTestedAt(), names.nameOf(version.getTestedByUserPublicId()));
    }
}
