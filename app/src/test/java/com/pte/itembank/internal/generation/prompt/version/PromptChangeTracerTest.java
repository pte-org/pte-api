package com.pte.itembank.internal.generation.prompt.version;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.prompt.PromptContent;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptChecklistRow;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptProposalRequest;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptStatusRequest;
import com.pte.itembank.internal.generation.prompt.version.dto.PromptVersionResponse;
import com.pte.itembank.internal.generation.review.PromptTrace;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.pte.itembank.internal.generation.prompt.version.PromptVersionTestKit.admin;
import static org.assertj.core.api.Assertions.assertThat;

class PromptChangeTracerTest {

    private final PromptVersionTestKit kit = new PromptVersionTestKit();
    private final PromptChangeTracer tracer = new PromptChangeTracer(kit.repository, PromptVersionTestKit.CODEC);
    private final CurrentUser admin = admin();

    private void apply(String category, String key, PromptContent content, List<PromptChecklistRow> rows) {
        AiPromptKind kind = "REVIEW".equals(category) ? AiPromptKind.REVIEWER : AiPromptKind.GENERATOR;
        PromptVersionResponse proposal = kit.commands.saveProposal(category, key, new PromptProposalRequest(content,
                null, kit.live(kind, key).getVersionNo(), rows), admin);
        kit.commands.changeStatus(proposal.publicId(), new PromptStatusRequest(PromptStatusRequest.Action.APPROVE,
                null), admin);
    }

    private PromptContent readAloudWith(String line) {
        PromptContent view = kit.mapper.toResponse(kit.live(AiPromptKind.GENERATOR, "READ_ALOUD")).content();
        List<PromptContent.Section> sections = new ArrayList<>();
        for (PromptContent.Section section : view.sections()) {
            List<Block> blocks = new ArrayList<>(section.blocks());
            if ("requirements".equals(section.id())) {
                blocks.add(Block.list("", List.of(line)));
            }
            sections.add(new PromptContent.Section(section.id(), section.title(), blocks));
        }
        return new PromptContent(view.title(), view.intro(), sections);
    }

    @Test
    void aPromptNeverChangedSinceItWasShippedHasNoChanges() {
        PromptTrace trace = tracer.trace("READ_ALOUD");

        assertThat(trace.hasChanges()).isFalse();
        assertThat(trace.versions()).containsKeys(PromptTrace.SOURCE_WRITER, PromptTrace.SOURCE_SHARED,
                PromptTrace.SOURCE_REVIEWER);
    }

    @Test
    void aLineAddedToTheWriterPromptIsTracedOnceApplied() {
        apply("GENERATION", "READ_ALOUD", readAloudWith("Use a red umbrella."), null);

        PromptTrace trace = tracer.trace("READ_ALOUD");

        assertThat(trace.added()).singleElement().satisfies(line -> {
            assertThat(line.id()).isEqualTo("r1");
            assertThat(line.source()).isEqualTo(PromptTrace.SOURCE_WRITER);
            assertThat(line.text()).isEqualTo("Use a red umbrella.");
            assertThat(line.verdict()).isEqualTo(PromptTrace.NOT_REPORTED);
        });
        assertThat(tracer.trace("WRITE_ESSAY").added()).isEmpty();
    }

    @Test
    void aCriterionAddedToTheReviewerChecklistIsTracedUnderItsKey() {
        PromptVersionResponse view = kit.mapper.toResponse(kit.live(AiPromptKind.REVIEWER, "REVIEWER"));
        List<PromptChecklistRow> rows = new ArrayList<>(view.checklist());
        rows.add(new PromptChecklistRow(null, "Ocean topic", "Is it about the ocean?", false));

        apply("REVIEW", "REVIEWER", new PromptContent(view.content().title(), List.of(Block.text("", "Be strict.")),
                view.content().sections()), rows);

        assertThat(tracer.trace("READ_ALOUD").added()).filteredOn(line -> line.source()
                .equals(PromptTrace.SOURCE_REVIEWER)).singleElement()
                .satisfies(line -> assertThat(line.id()).isEqualTo("oceanTopic"));
    }

    @Test
    void addedLinesAreCappedAndTheRestCounted() {
        PromptContent content = readAloudWith("Line 0.");
        for (int index = 1; index < PromptChangeTracer.MAX_LINES + 5; index++) {
            List<PromptContent.Section> sections = new ArrayList<>();
            for (PromptContent.Section section : content.sections()) {
                List<Block> blocks = new ArrayList<>(section.blocks());
                if ("requirements".equals(section.id())) {
                    blocks.add(Block.list("", List.of("Line " + index + ".")));
                }
                sections.add(new PromptContent.Section(section.id(), section.title(), blocks));
            }
            content = new PromptContent(content.title(), content.intro(), sections);
        }
        apply("GENERATION", "READ_ALOUD", content, null);

        PromptTrace trace = tracer.trace("READ_ALOUD");

        assertThat(trace.added()).hasSize(PromptChangeTracer.MAX_LINES);
        assertThat(trace.notTraced()).isEqualTo(5);
    }
}
