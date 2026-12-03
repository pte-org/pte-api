package com.pte.itembank.internal.generation.prompt;

import com.pte.itembank.PromptDocument;
import com.pte.itembank.PromptTexts;
import com.pte.itembank.internal.generation.domain.AiPromptKind;
import com.pte.itembank.internal.generation.domain.AiPromptStatus;
import com.pte.itembank.internal.generation.domain.AiPromptVersion;
import com.pte.itembank.internal.generation.repository.AiPromptVersionRepository;
import com.pte.scoring.internal.rubric.catalog.RubricCatalogImpl;
import com.pte.scoring.internal.service.ScoringPromptCatalogService;
import com.pte.scoring.internal.vendor.feedback.PracticeFeedbackPrompts;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.scoring.rubric.RubricParameters;
import com.pte.scoring.rubric.RubricTraits;
import com.pte.scoring.rubric.TaskRubric;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Parity gate of phase 3: rebuilding the locked level descriptions from an untouched rubric version gives, for every
 * exam and practice scoring prompt, exactly the text that was stored; a version with its own texts sends them.
 */
class LockedSectionsParityTest {

    private static final RubricCatalog CATALOG = new RubricCatalogImpl();
    private static final PromptContentCodec CODEC = new PromptContentCodec(JsonMapper.builder().build());

    private final AiPromptVersionRepository versions = mock(AiPromptVersionRepository.class);
    private final PromptTextsService texts = new PromptTextsService(versions, CODEC, Clock.systemUTC());

    @Test
    void untouchedVersionsSendEveryStoredScoringPromptUnchanged() {
        int compared = 0;
        for (TaskRubric task : CATALOG.all()) {
            EffectiveRubric rubric = new EffectiveRubric(task, CATALOG.defaultParameters(task.taskType()));
            compared += compare(ScoringPromptCatalogService.document(task),
                    ScoringPromptCatalogService.document(rubric.effectiveTask()));
            if (PracticeFeedbackPrompts.taskTypes().contains(task.taskType())) {
                compared += compare(PracticeFeedbackPrompts.document(task),
                        PracticeFeedbackPrompts.document(rubric.effectiveTask()));
            }
        }
        assertThat(compared).isGreaterThanOrEqualTo(10);
    }

    @Test
    void aVersionWithItsOwnTextsSendsThemInTheLockedSection() {
        TaskRubric task = CATALOG.find("WRITE_ESSAY").orElseThrow();
        RubricParameters defaults = CATALOG.defaultParameters(task.taskType());
        List<String> content = new ArrayList<>();
        for (int level = 0; level <= 7; level++) {
            content.add("Edited level " + level);
        }
        EffectiveRubric edited = new EffectiveRubric(task, new RubricParameters(defaults.traitWeights(),
                defaults.formBands(), defaults.gateEnabled(), "1", Map.of(RubricTraits.CONTENT, content), Map.of()));
        stub(ScoringPromptCatalogService.document(task));

        String sent = texts.active(PromptTexts.SCORING_CATEGORY, task.taskType(),
                locked(ScoringPromptCatalogService.document(edited.effectiveTask()))).orElseThrow().text();

        assertThat(sent).contains("7: Edited level 7").doesNotContain("The essay fully addresses the prompt in depth");
        assertThat(texts.active(PromptTexts.SCORING_CATEGORY, task.taskType()).orElseThrow().text())
                .contains("The essay fully addresses the prompt in depth");
    }

    /** Stores {@code seeded} as the seeder would, then checks the rebuilt text equals the stored one; 1 if compared. */
    private int compare(PromptDocument seeded, PromptDocument rebuilt) {
        if (seeded.sections().stream().noneMatch(PromptDocument.Section::locked)) {
            return 0;
        }
        stub(seeded);
        Optional<PromptTexts.ActivePrompt> stored = texts.active(PromptTexts.SCORING_CATEGORY, seeded.key());
        Optional<PromptTexts.ActivePrompt> sent = texts.active(PromptTexts.SCORING_CATEGORY, seeded.key(),
                locked(rebuilt));
        assertThat(sent.orElseThrow().text()).as(seeded.key()).isEqualTo(stored.orElseThrow().text());
        return 1;
    }

    private void stub(PromptDocument seeded) {
        List<PromptContent.Section> sections = seeded.sections().stream()
                .map(PromptSeeder::sentToModel).filter(Objects::nonNull).toList();
        PromptContent content = new PromptContent(seeded.key(), List.of(), sections);
        AiPromptVersion version = AiPromptVersion.seeded(AiPromptKind.SCORER, seeded.key(), CODEC.write(content),
                CODEC.hash(content), Instant.EPOCH);
        when(versions.findByKindAndPromptKeyAndStatus(eq(AiPromptKind.SCORER), anyString(), eq(AiPromptStatus.ACTIVE)))
                .thenReturn(Optional.of(version));
    }

    private static List<PromptDocument.Section> locked(PromptDocument document) {
        return document.sections().stream().filter(PromptDocument.Section::locked).toList();
    }
}
