package com.pte.reporting.internal.formula;

import com.pte.reporting.internal.formula.version.ActiveSkillFormulaProvider;
import com.pte.reporting.internal.formula.version.AppliedFormula;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import static org.mockito.quality.Strictness.LENIENT;

/** Formulas for tests that score something, without a database. */
public final class TestFormulas {

    private TestFormulas() {
    }

    /** The formula V80 seeds as version 1. */
    public static AppliedFormula seeded() {
        return applied(1, FormulaTestBlocks.seeded(), ScoreRounding.HALF_UP);
    }

    public static AppliedFormula applied(int versionNo, List<FormulaBlock> blocks, ScoreRounding rounding) {
        return new AppliedFormula(versionNo, blocks, FormulaCompiler.compile(blocks, rounding).formula());
    }

    /** A different formula, version 2: {@code 100 * SUM(w * avg / 100) / SUM(w)}, on a 0-100 scale. */
    public static AppliedFormula percent() {
        return applied(2, List.of(FormulaBlock.number("100"), FormulaBlock.operator("*"), FormulaTestBlocks.ratio()),
                ScoreRounding.HALF_UP);
    }

    /** A provider whose ACTIVE formula is the seeded one. */
    public static ActiveSkillFormulaProvider seededProvider() {
        return provider(seeded());
    }

    public static ActiveSkillFormulaProvider provider(AppliedFormula active) {
        ActiveSkillFormulaProvider provider = mock(ActiveSkillFormulaProvider.class,
                withSettings().strictness(LENIENT));
        when(provider.applied()).thenReturn(active);
        when(provider.active()).thenReturn(active.formula());
        return provider;
    }
}
