package com.pte.scoring.internal.rubric.formula;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.shared.formula.FormulaBlock;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The stored JSON of an item formula: a list of blocks, each {@code {"type", "value"?, "children"?}}. Reading is as
 * strict about shape as the rest of the parameters; whether the blocks make a formula is the parser's question.
 */
public final class ItemFormulaJson {

    private static final String TYPE = "type";
    private static final String VALUE = "value";
    private static final String CHILDREN = "children";
    private static final Set<String> KEYS = Set.of(TYPE, VALUE, CHILDREN);

    private ItemFormulaJson() {
    }

    public static List<FormulaBlock> decode(JsonNode blocks) {
        if (!blocks.isArray()) {
            throw malformed();
        }
        List<FormulaBlock> decoded = new ArrayList<>();
        blocks.forEach(block -> decoded.add(decodeBlock(block)));
        return decoded;
    }

    public static void encode(ArrayNode target, List<FormulaBlock> blocks) {
        for (FormulaBlock block : blocks) {
            ObjectNode node = target.addObject();
            node.put(TYPE, block.type().name());
            if (block.value() != null) {
                node.put(VALUE, block.value());
            }
            if (block.children() != null) {
                encode(node.putArray(CHILDREN), block.children());
            }
        }
    }

    private static FormulaBlock decodeBlock(JsonNode block) {
        if (!block.isObject() || !KEYS.containsAll(block.propertyNames())) {
            throw malformed();
        }
        JsonNode value = block.get(VALUE);
        if (value != null && !value.isNull() && !value.isString()) {
            throw malformed();
        }
        JsonNode children = block.get(CHILDREN);
        return new FormulaBlock(type(block.get(TYPE)), value == null || value.isNull() ? null : value.asString(),
                children == null || children.isNull() ? null : decode(children));
    }

    private static FormulaBlock.Type type(JsonNode node) {
        if (node != null && node.isString()) {
            for (FormulaBlock.Type type : FormulaBlock.Type.values()) {
                if (type.name().equals(node.asString())) {
                    return type;
                }
            }
        }
        throw malformed();
    }

    private static RubricVersionException malformed() {
        return new RubricVersionException(HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
    }
}
