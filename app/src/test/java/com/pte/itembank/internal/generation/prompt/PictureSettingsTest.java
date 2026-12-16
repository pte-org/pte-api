package com.pte.itembank.internal.generation.prompt;

import com.pte.itembank.PromptDocument.Block;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PictureSettingsTest {

    @Test
    void theShippedPicturePromptNoLongerCarriesTheSettings() {
        PromptContent shipped = PromptTestRegistry.codec().read(PromptTestRegistry
                .find(AiPromptKind.GENERATOR, "DESCRIBE_IMAGE_PICTURE").orElseThrow().getContent());

        assertThat(shipped.sections()).extracting(PromptContent.Section::id).doesNotContain(PictureSettings.SECTION_ID);
        assertThat(PromptTextAssembler.assemble(shipped)).doesNotContain("maxImageAttempts");
    }

    @Test
    void theSettingsSectionOfAnOlderVersionIsNeverSentToTheWriter() {
        PromptContent older = new PromptContent("Picture", List.of(Block.text("", "Paint it.")), List.of(
                new PromptContent.Section(PictureSettings.SECTION_ID, "Image Settings",
                        List.of(Block.fields("", List.of("maxImageAttempts: 4", "whenImageFails: ASK"))))));

        assertThat(PromptTextAssembler.assemble(PictureSettings.withoutSettings(older)))
                .contains("Paint it.").doesNotContain("maxImageAttempts");
    }
}
