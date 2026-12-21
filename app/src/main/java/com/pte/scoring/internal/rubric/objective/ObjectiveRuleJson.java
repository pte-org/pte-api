package com.pte.scoring.internal.rubric.objective;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.rubric.ObjectiveRuleFamily.Field;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The stored JSON of an answer-key rule policy: an object of the policy fields a version changed
 * ({@code {"credit": "ALL_OR_NOTHING", "wrongPenalty": 0}}); a field left out keeps the default. Reading is as strict
 * as the rest of the parameters (known keys, right JSON types); which fields a task type may set is the validator's
 * question.
 */
public final class ObjectiveRuleJson {

    private static final Set<String> KEYS = Arrays.stream(Field.values()).map(Field::key).collect(Collectors.toSet());

    private ObjectiveRuleJson() {
    }

    public static ObjectiveRulePolicy decode(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw malformed();
        }
        node.properties().forEach(entry -> {
            if (!KEYS.contains(entry.getKey())) {
                throw malformed();
            }
        });
        ObjectiveRulePolicy fallback = ObjectiveRulePolicy.DEFAULT;
        return new ObjectiveRulePolicy(
                enumOf(node.get(Field.CREDIT.key()), ObjectiveRulePolicy.Credit.class, fallback.credit()),
                integer(node.get(Field.WRONG_PENALTY.key()), fallback.wrongPenalty()),
                enumOf(node.get(Field.ORDER_UNIT.key()), ObjectiveRulePolicy.OrderUnit.class, fallback.orderUnit()),
                bool(node.get(Field.CASE_SENSITIVE.key()), fallback.caseSensitive()),
                enumOf(node.get(Field.WORD_ORDER.key()), ObjectiveRulePolicy.WordOrder.class, fallback.wordOrder()),
                integer(node.get(Field.RIGHT_SCORE.key()), fallback.rightScore()),
                integer(node.get(Field.WRONG_SCORE.key()), fallback.wrongScore()));
    }

    /** Writes only what differs from the default, so a version's diff names exactly the choices it changed. */
    public static void encode(ObjectNode node, ObjectiveRulePolicy policy) {
        ObjectiveRulePolicy fallback = ObjectiveRulePolicy.DEFAULT;
        if (policy.credit() != fallback.credit()) {
            node.put(Field.CREDIT.key(), policy.credit().name());
        }
        if (policy.wrongPenalty() != fallback.wrongPenalty()) {
            node.put(Field.WRONG_PENALTY.key(), policy.wrongPenalty());
        }
        if (policy.orderUnit() != fallback.orderUnit()) {
            node.put(Field.ORDER_UNIT.key(), policy.orderUnit().name());
        }
        if (policy.caseSensitive() != fallback.caseSensitive()) {
            node.put(Field.CASE_SENSITIVE.key(), policy.caseSensitive());
        }
        if (policy.wordOrder() != fallback.wordOrder()) {
            node.put(Field.WORD_ORDER.key(), policy.wordOrder().name());
        }
        if (policy.rightScore() != fallback.rightScore()) {
            node.put(Field.RIGHT_SCORE.key(), policy.rightScore());
        }
        if (policy.wrongScore() != fallback.wrongScore()) {
            node.put(Field.WRONG_SCORE.key(), policy.wrongScore());
        }
    }

    private static <E extends Enum<E>> E enumOf(JsonNode node, Class<E> type, E fallback) {
        if (node == null) {
            return fallback;
        }
        if (node.isString()) {
            for (E value : type.getEnumConstants()) {
                if (value.name().equals(node.asString())) {
                    return value;
                }
            }
        }
        throw malformed();
    }

    private static int integer(JsonNode node, int fallback) {
        if (node == null) {
            return fallback;
        }
        if (!node.isInt()) {
            throw malformed();
        }
        return node.intValue();
    }

    private static boolean bool(JsonNode node, boolean fallback) {
        if (node == null) {
            return fallback;
        }
        if (!node.isBoolean()) {
            throw malformed();
        }
        return node.booleanValue();
    }

    private static RubricVersionException malformed() {
        return new RubricVersionException(HttpStatus.BAD_REQUEST, RubricConstants.RUBRIC_PARAMETERS_MALFORMED);
    }
}
