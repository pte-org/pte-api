package com.pte.reporting.internal.formula.version;

import com.pte.reporting.ScoreRounding;
import com.pte.reporting.SkillFormula;
import com.pte.reporting.internal.formula.FormulaBlock;
import com.pte.reporting.internal.formula.FormulaCompiler;
import com.pte.reporting.internal.formula.FormulaConstants;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

/** Blocks as stored JSON, and the step from blocks to a usable formula. */
@Component
public class SkillFormulaCodec {

    private static final TypeReference<List<FormulaBlock>> BLOCKS = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public SkillFormulaCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String encode(List<FormulaBlock> blocks) {
        return objectMapper.writeValueAsString(blocks);
    }

    public List<FormulaBlock> decode(String json) {
        return objectMapper.readValue(json, BLOCKS);
    }

    /** The formula the blocks describe; a 400 listing every bad block when they describe none. */
    SkillFormula compile(List<FormulaBlock> blocks, ScoreRounding rounding) {
        if (rounding == null) {
            throw new SkillFormulaException(HttpStatus.BAD_REQUEST, FormulaConstants.FORMULA_INVALID);
        }
        FormulaCompiler.Compilation compilation = FormulaCompiler.compile(blocks, rounding);
        if (!compilation.valid()) {
            throw new SkillFormulaException(HttpStatus.BAD_REQUEST, FormulaConstants.FORMULA_INVALID,
                    compilation.errors());
        }
        return compilation.formula();
    }

    /** As {@link #compile}, for stored blocks: unreadable or invalid ones are a fault of the platform, not a 400. */
    SkillFormula compileStored(String json, ScoreRounding rounding) {
        try {
            FormulaCompiler.Compilation compilation = FormulaCompiler.compile(decode(json), rounding);
            if (compilation.valid()) {
                return compilation.formula();
            }
        } catch (JacksonException unreadable) {
            SkillFormulaException failure = unavailable();
            failure.initCause(unreadable);
            throw failure;
        }
        throw unavailable();
    }

    static SkillFormulaException unavailable() {
        return new SkillFormulaException(HttpStatus.INTERNAL_SERVER_ERROR, FormulaConstants.ACTIVE_UNAVAILABLE);
    }
}
