package com.pte.scoring.internal.rubric.service;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.rubric.EffectiveRubric;
import com.pte.scoring.rubric.LevelDescriptor;
import com.pte.scoring.rubric.RubricTraits;
import com.pte.scoring.rubric.TaskRubric;
import com.pte.scoring.rubric.TraitDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.seedWithoutWeights;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CATALOG;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.CODEC;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.JSON;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.assertRubricVersionError;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.child;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.defaultsJson;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.editTask;
import static com.pte.scoring.internal.rubric.service.RubricVersionFixtures.seedJson;
import static org.assertj.core.api.Assertions.assertThat;

/** Level counts, level texts and thresholds a version may change, and that an untouched version is unchanged. */
class LevelParametersValidatorTest {

    private static final String WE = "WRITE_ESSAY";
    private static final String RS = "REPEAT_SENTENCE";
    private static final String RA = "READ_ALOUD";
    private static final String ASQ = "ANSWER_SHORT_QUESTION";
    private static final int CATALOG_VERSION = RubricConstants.CATALOG_VERSION;

    private final RubricParametersValidator validator = new RubricParametersValidator(CATALOG, CODEC);

    @Test
    void storedVersionsWithoutTheNewKeysReadAndWriteBackByteForByte() {
        // Key order inside an object is not significant (and maps do not keep it); the content must be identical.
        assertThat(JSON.readTree(CODEC.encode(CODEC.decode(seedJson())))).isEqualTo(seedWithoutWeights());
        assertThat(JSON.readTree(CODEC.encode(CODEC.decode(defaultsJson())))).isEqualTo(JSON.readTree(defaultsJson()));
        assertThat(CODEC.decode(defaultsJson()).taskTypes().values())
                .allSatisfy(task -> {
                    assertThat(task.levelTexts()).isEmpty();
                    assertThat(task.levelThresholds()).isEmpty();
                });
    }

    @Test
    void untouchedParametersGiveEveryTraitItsCatalogScaleAndTexts() {
        StoredRubricParameters stored = validator.validate(defaultsJson(), CATALOG_VERSION);
        for (TaskRubric task : CATALOG.all()) {
            EffectiveRubric rubric = new EffectiveRubric(task, stored.taskTypes().get(task.taskType()));
            for (TraitDefinition trait : task.traits()) {
                assertThat(rubric.levelsOf(trait)).isEqualTo(trait.levels());
                assertThat(rubric.thresholdsOf(trait.key())).isEmpty();
                if (!trait.scale().isPerWord()) {
                    assertThat(rubric.maxOf(trait, null)).as(task.taskType() + " " + trait.key())
                            .isEqualTo(RubricTraits.FORM.equals(trait.key())
                                    ? rubric.effectiveFormRule().maxBand() : trait.scale().fixedMax());
                }
            }
        }
    }

    @Test
    void anAiTraitGetsAnotherNumberOfLevelsFromItsTexts() {
        String json = editTask(WE, task -> {
            child(task, RubricConstants.PARAM_TRAIT_SCALES).put(RubricTraits.CONTENT, 7);
            texts(task, RubricTraits.CONTENT, 8);
        });

        EffectiveRubric rubric = effective(json, WE);
        TraitDefinition content = trait(WE, RubricTraits.CONTENT);
        assertThat(rubric.maxOf(content, null)).isEqualTo(7);
        assertThat(rubric.levelsOf(content)).extracting(LevelDescriptor::text).last().isEqualTo("Level 7");
        assertThat(JSON.readTree(CODEC.encode(CODEC.decode(json)))).isEqualTo(JSON.readTree(json));
    }

    @Test
    void textsMustNameEveryLevelOfTheScale() {
        assertRubricVersionError(() -> validator.validate(editTask(WE, task -> {
            child(task, RubricConstants.PARAM_TRAIT_SCALES).put(RubricTraits.CONTENT, 7);
            texts(task, RubricTraits.CONTENT, 7);
        }), CATALOG_VERSION), HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_PARAMETERS_STRUCTURE_MISMATCH);
        assertRubricVersionError(() -> validator.validate(editTask(WE, task -> texts(task, RubricTraits.CONTENT, 8)),
                CATALOG_VERSION), HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_PARAMETERS_STRUCTURE_MISMATCH);
        assertRubricVersionError(() -> validator.validate(editTask(WE, task -> {
            ArrayNode levels = texts(task, RubricTraits.CONTENT, 7);
            levels.set(3, " ");
        }), CATALOG_VERSION), HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_LEVEL_TEXTS_INVALID);
    }

    @Test
    void anAzureTraitAddsALevelWithAThresholdAndItsText() {
        String json = editTask(RS, task -> {
            child(task, RubricConstants.PARAM_TRAIT_SCALES).put(RubricTraits.PRONUNCIATION, 6);
            thresholds(task, RubricTraits.PRONUNCIATION, 30, 45, 60, 75, 90, 95);
            texts(task, RubricTraits.PRONUNCIATION, 7);
        });

        EffectiveRubric rubric = effective(json, RS);
        assertThat(rubric.maxOf(trait(RS, RubricTraits.PRONUNCIATION), null)).isEqualTo(6);
        assertThat(rubric.thresholdsOf(RubricTraits.PRONUNCIATION)).containsExactly(30, 45, 60, 75, 90, 95);
    }

    @Test
    void thresholdsMustRiseAndBelongToABandedTrait() {
        assertRubricVersionError(() -> validator.validate(editTask(RS,
                task -> thresholds(task, RubricTraits.ORAL_FLUENCY, 30, 45, 45, 75, 90)), CATALOG_VERSION),
                HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_LEVEL_THRESHOLDS_INVALID);
        assertRubricVersionError(() -> validator.validate(editTask(WE,
                task -> thresholds(task, RubricTraits.CONTENT, 1, 2, 3, 4, 5, 6)), CATALOG_VERSION),
                HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_LEVEL_THRESHOLDS_INVALID);
        assertRubricVersionError(() -> validator.validate(editTask(RS,
                task -> thresholds(task, RubricTraits.ORAL_FLUENCY, 30, 45, 60, 75, 101)), CATALOG_VERSION),
                HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_LEVEL_THRESHOLDS_INVALID);
    }

    @Test
    void repeatSentenceContentTakesItsShareOfWordsPerLevel() {
        String json = editTask(RS, task -> {
            child(task, RubricConstants.PARAM_TRAIT_SCALES).put(RubricTraits.CONTENT, 4);
            thresholds(task, RubricTraits.CONTENT, 0, 40, 80, 100);
            texts(task, RubricTraits.CONTENT, 5);
        });

        assertThat(effective(json, RS).maxOf(trait(RS, RubricTraits.CONTENT), null)).isEqualTo(4);
    }

    @Test
    void formGetsAnotherNumberOfLevelsFromItsTextsAndItsBandsMustReachTheNewTop() {
        String json = editTask(WE, task -> {
            child(task, RubricConstants.PARAM_TRAIT_SCALES).put(RubricTraits.FORM, 3);
            texts(task, RubricTraits.FORM, 4);
            formBands(task, new int[]{200, 300, 3}, new int[]{120, 199, 1});
        });

        assertThat(effective(json, WE).maxOf(trait(WE, RubricTraits.FORM), null)).isEqualTo(3);
        assertRubricVersionError(() -> validator.validate(editTask(WE, task -> {
            child(task, RubricConstants.PARAM_TRAIT_SCALES).put(RubricTraits.FORM, 3);
            texts(task, RubricTraits.FORM, 4);
            formBands(task, new int[]{200, 300, 2}, new int[]{120, 199, 1});
        }), CATALOG_VERSION), HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_FORM_BANDS_INVALID);
    }

    @Test
    void aFormulaTraitKeepsItsScaleButItsTextsMayChange() {
        assertRubricVersionError(() -> validator.validate(editTask(ASQ,
                task -> child(task, RubricConstants.PARAM_TRAIT_SCALES).put(RubricTraits.VOCABULARY, 2)),
                CATALOG_VERSION), HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_PARAMETERS_STRUCTURE_MISMATCH);

        String edited = editTask(ASQ, task -> texts(task, RubricTraits.VOCABULARY, 2));
        assertThat(effective(edited, ASQ).levelsOf(trait(ASQ, RubricTraits.VOCABULARY)))
                .extracting(LevelDescriptor::text).containsExactly("Level 0", "Level 1");
        int perWordLevels = trait(RA, RubricTraits.CONTENT).levels().size();
        validator.validate(editTask(RA, task -> texts(task, RubricTraits.CONTENT, perWordLevels)), CATALOG_VERSION);
    }

    private EffectiveRubric effective(String json, String taskType) {
        StoredRubricParameters stored = validator.validate(json, CATALOG_VERSION);
        return new EffectiveRubric(task(taskType), stored.taskTypes().get(taskType));
    }

    private static TaskRubric task(String taskType) {
        return CATALOG.find(taskType).orElseThrow();
    }

    private static TraitDefinition trait(String taskType, String key) {
        return task(taskType).trait(key).orElseThrow();
    }

    private static ArrayNode texts(ObjectNode task, String trait, int count) {
        ArrayNode levels = object(task, RubricConstants.PARAM_LEVEL_TEXTS).putArray(trait);
        for (int level = 0; level < count; level++) {
            levels.add("Level " + level);
        }
        return levels;
    }

    private static void thresholds(ObjectNode task, String trait, int... values) {
        ArrayNode thresholds = object(task, RubricConstants.PARAM_LEVEL_THRESHOLDS).putArray(trait);
        for (int value : values) {
            thresholds.add(value);
        }
    }

    /** Each row is minWords, maxWords, band. */
    private static void formBands(ObjectNode task, int[]... rows) {
        ArrayNode bands = task.putArray(RubricConstants.PARAM_FORM_BANDS);
        for (int[] row : rows) {
            bands.addObject().put(RubricConstants.PARAM_BAND_MIN_WORDS, row[0])
                    .put(RubricConstants.PARAM_BAND_MAX_WORDS, row[1]).put(RubricConstants.PARAM_BAND_SCORE, row[2]);
        }
    }

    private static ObjectNode object(ObjectNode task, String key) {
        return task.has(key) ? (ObjectNode) task.get(key) : task.putObject(key);
    }
}
