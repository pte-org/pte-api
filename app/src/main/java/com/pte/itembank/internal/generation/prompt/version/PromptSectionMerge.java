package com.pte.itembank.internal.generation.prompt.version;

import com.pte.itembank.internal.generation.constant.PromptVersionConstants;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.exception.AiPromptException;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * Puts an editor's sections back into the stored prompt. The editor only ever saw the expert sections, so the system
 * sections are taken from the stored document unchanged and keep their places; the edited expert sections fill the
 * places the expert sections had, in the editor's order, and any extra ones follow the last of those places.
 */
final class PromptSectionMerge {

    private PromptSectionMerge() {
    }

    static PromptContent merge(AiPromptKind kind, String promptKey, PromptContent stored, PromptContent edited) {
        if (!PromptSections.split(kind, promptKey)) {
            return edited;
        }
        List<PromptContent.Section> experts = new ArrayList<>();
        for (PromptContent.Section section : edited.sections()) {
            if (PromptSections.isShownLocked(kind, section.id())) {
                continue; // shown read-only: the stored section is kept whatever came back
            }
            if (stored.sections().contains(section) && !PromptSections.isExpert(kind, promptKey, section)) {
                continue; // a client that sends the whole prompt: an untouched system section is not an edit
            }
            if (!PromptSections.isExpert(kind, promptKey, section) || isStoredSystem(kind, promptKey, stored, section)) {
                throw new AiPromptException(HttpStatus.BAD_REQUEST, PromptVersionConstants.CONTENT_INVALID,
                        PromptVersionConstants.PROBLEM_SYSTEM_SECTION);
            }
            experts.add(section);
        }
        List<PromptContent.Section> merged = new ArrayList<>();
        int next = 0;
        int lastExpertPlace = -1;
        for (PromptContent.Section section : stored.sections()) {
            if (PromptSections.isExpert(kind, promptKey, section)) {
                if (next < experts.size()) {
                    merged.add(experts.get(next++));
                    lastExpertPlace = merged.size() - 1;
                }
            } else {
                merged.add(section);
            }
        }
        merged.addAll(lastExpertPlace + 1, experts.subList(next, experts.size()));
        return new PromptContent(edited.title(), edited.intro(), merged);
    }

    /** An edited section may not reuse the id of a system section of the stored prompt. */
    private static boolean isStoredSystem(AiPromptKind kind, String promptKey, PromptContent stored,
                                          PromptContent.Section edited) {
        return stored.sections().stream().anyMatch(section -> section.id().equals(edited.id())
                && !PromptSections.isExpert(kind, promptKey, section));
    }
}
