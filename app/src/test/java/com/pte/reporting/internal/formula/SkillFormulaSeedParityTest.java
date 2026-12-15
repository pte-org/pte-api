package com.pte.reporting.internal.formula;

import com.pte.reporting.internal.formula.version.SkillFormulaCodec;
import com.pte.shared.formula.FormulaBlock;
import com.pte.shared.formula.ScoreRounding;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static com.pte.reporting.internal.formula.FormulaTestBlocks.compile;
import static com.pte.reporting.internal.formula.FormulaTestBlocks.seeded;
import static org.assertj.core.api.Assertions.assertThat;

/** The formula V80 seeds is the one the parity tests prove equal to the old hard-coded calculation. */
class SkillFormulaSeedParityTest {

    private static final String QUOTE = "$formula_v1$";

    @Test
    void theSeededJsonIsTheReferenceFormula() throws IOException {
        String sql = migration();
        String json = sql.substring(sql.indexOf(QUOTE + "\n") + QUOTE.length(), sql.lastIndexOf(QUOTE));
        SkillFormulaCodec codec = new SkillFormulaCodec(JsonMapper.builder().build());

        List<FormulaBlock> blocks = codec.decode(json);
        String expression = compile(blocks, ScoreRounding.HALF_UP).expression();

        assertThat(expression).isEqualTo(compile(seeded()).expression());
        assertThat(sql).contains("'" + expression + "', 'HALF_UP'");
        assertThat(codec.decode(codec.encode(blocks))).isEqualTo(blocks);
    }

    private static String migration() throws IOException {
        try (InputStream stream = SkillFormulaSeedParityTest.class
                .getResourceAsStream("/db/migration/V80__skill_score_formulas.sql")) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }
}
