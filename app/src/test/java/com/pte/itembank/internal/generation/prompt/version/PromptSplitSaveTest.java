package com.pte.itembank.internal.generation.prompt.version;

import com.pte.itembank.internal.generation.prompt.version.checklist.ChecklistRows;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.constant.PromptVersionConstants;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.exception.AiPromptException;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptProposalRequest;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptVersionResponse;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.pte.itembank.internal.generation.prompt.version.PromptVersionTestKit.staff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Saving a split prompt from what the editor sees: the expert sections only, merged into what is stored. */
class PromptSplitSaveTest {

    private static final String CATEGORY = "GENERATION";
    private static final String KEY = "READ_ALOUD";

    private final PromptVersionTestKit kit = new PromptVersionTestKit();

    private PromptVersionResponse liveView() {
        return kit.mapper.toResponse(kit.live(AiPromptKind.GENERATOR, KEY));
    }

    private static PromptContent withExtraRequirement(PromptContent view, String line) {
        List<PromptContent.Section> sections = new ArrayList<>();
        for (PromptContent.Section section : view.sections()) {
            List<Block> blocks = new ArrayList<>(section.blocks());
            if (section.id().equals("requirements")) {
                blocks.add(Block.list("", List.of(line)));
            }
            sections.add(new PromptContent.Section(section.id(), section.title(), blocks));
        }
        return new PromptContent(view.title(), view.intro(), sections);
    }

    @Test
    void theEditorReceivesNoSystemSectionsTokensOrOutputFieldsForAnySplitPrompt() {
        for (AiPromptVersion version : kit.visibleForTest()) {
            if (!PromptSections.split(version.getKind(), version.getPromptKey())) {
                continue;
            }
            PromptVersionResponse response = kit.mapper.toResponse(version);
            assertThat(response.content().sections()).extracting(PromptContent.Section::id)
                    .doesNotContainAnyElementsOf(PromptSections.shippedSystem(version.getKind(), version.getPromptKey()));
            assertThat(response.assembledText()).as("%s %s", version.getKind(), version.getPromptKey())
                    .doesNotContainPattern("\\{[a-zA-Z]+}");
            assertThat(response.placeholders()).isEmpty();
            response.content().sections().forEach(section ->
                    assertThat(response.sectionUsage()).containsKey(section.id()));
            assertThat(response.content().sections()).extracting(PromptContent.Section::id)
                    .doesNotContain(version.getKind() == AiPromptKind.REVIEWER ? ChecklistRows.SECTION_ID : "-");
        }
    }

    @Test
    void anExpertEditKeepsEverySystemSectionOfTheStoredPrompt() {
        PromptVersionResponse view = liveView();
        PromptContent stored = PromptVersionTestKit.CODEC.read(kit.live(AiPromptKind.GENERATOR, KEY).getContent());

        PromptVersionResponse saved = kit.commands.saveProposal(CATEGORY, KEY, new PromptProposalRequest(
                withExtraRequirement(view.content(), "Use a red umbrella."), null, view.versionNo()), staff());

        PromptContent proposal = PromptVersionTestKit.CODEC.read(kit.byId(saved.publicId()).orElseThrow().getContent());
        stored.sections().stream().filter(section -> !PromptSections.isExpert(AiPromptKind.GENERATOR, KEY, section))
                .forEach(section -> assertThat(proposal.sections()).contains(section));
        assertThat(saved.assembledText()).contains("Use a red umbrella.");
    }

    @Test
    void aSaveStartedOnAnOlderVersionInUseIsRefused() {
        PromptVersionResponse view = liveView();

        assertThatThrownBy(() -> kit.commands.saveProposal(CATEGORY, KEY, new PromptProposalRequest(
                withExtraRequirement(view.content(), "x"), null, view.versionNo() - 1), staff()))
                .isInstanceOfSatisfying(AiPromptException.class, failure ->
                        assertThat(failure.getCode()).isEqualTo(PromptVersionConstants.CONCURRENT_CHANGE));
        assertThatThrownBy(() -> kit.commands.saveProposal(CATEGORY, KEY, new PromptProposalRequest(
                withExtraRequirement(view.content(), "x"), null, null), staff()))
                .isInstanceOf(AiPromptException.class);
    }

    @Test
    void editingAnOpenProposalNeedsItsLock() {
        CurrentUser author = staff();
        PromptVersionResponse view = liveView();
        kit.commands.saveProposal(CATEGORY, KEY, new PromptProposalRequest(
                withExtraRequirement(view.content(), "First."), null, view.versionNo()), author);

        assertThatThrownBy(() -> kit.commands.saveProposal(CATEGORY, KEY, new PromptProposalRequest(
                withExtraRequirement(view.content(), "Second."), null, view.versionNo()), author))
                .isInstanceOfSatisfying(AiPromptException.class, failure ->
                        assertThat(failure.getCode()).isEqualTo(PromptVersionConstants.CONCURRENT_CHANGE));
    }

    @Test
    void aReviewerSaveWithoutRowsKeepsTheChecklistAndRowsAddACriterion() {
        AiPromptVersion live = kit.live(AiPromptKind.REVIEWER, "REVIEWER");
        PromptVersionResponse view = kit.mapper.toResponse(live);
        List<com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow> rows =
                new ArrayList<>(view.checklist());
        rows.add(new com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow(null, "Ocean topic",
                "Is it about the ocean?", false));
        PromptContent withIntro = new PromptContent(view.content().title(), List.of(Block.text("", "Be strict.")),
                view.content().sections());

        CurrentUser author = staff();
        PromptVersionResponse saved = kit.commands.saveProposal("REVIEW", "REVIEWER",
                new PromptProposalRequest(withIntro, null, view.versionNo()), author);
        assertThat(saved.checklist()).hasSize(view.checklist().size());

        PromptVersionResponse withRow = kit.commands.saveProposal("REVIEW", "REVIEWER",
                new PromptProposalRequest(withIntro, saved.lockVersion(), view.versionNo(), rows), author);
        assertThat(withRow.checklist()).extracting(
                com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow::name).contains("Ocean topic");
        assertThat(PromptVersionTestKit.CODEC.read(kit.byId(withRow.publicId()).orElseThrow().getContent()).toString())
                .contains("Ocean topic (oceanTopic): Is it about the ocean?");
    }

    @Test
    void savingTheUnchangedViewChangesNothing() {
        PromptVersionResponse view = liveView();

        assertThatThrownBy(() -> kit.commands.saveProposal(CATEGORY, KEY,
                new PromptProposalRequest(view.content(), null, view.versionNo()), staff()))
                .isInstanceOfSatisfying(AiPromptException.class, failure ->
                        assertThat(failure.getCode()).isEqualTo(PromptVersionConstants.NO_CHANGE));
    }
}
