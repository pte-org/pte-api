package com.pte.scoring.internal.rubric.objective;

import com.pte.scoring.internal.constant.ObjectiveRuleConstants;
import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
import com.pte.scoring.rubric.ObjectiveRuleFamily.Field;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import com.pte.shared.formula.ScoreRounding;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The stored JSON of an answer-key rule policy: an object of the policy fields a version changed
 * ({@code {"credit": "ALL_OR_NOTHING", "wrongPoints": 50}}); a field left out keeps the default. Reading is as strict
 * as the rest of the parameters (known keys, right JSON types); which fields a task type may set is the validator's
 * question.
 *
 * <p>An older version stored the penalty as {@code wrongPenalty}, in right selections taken off. It is still read, as
 * {@code wrongPoints = 100 × wrongPenalty}, so such a version scores as before; it is never written.
 */
public final class ObjectiveRuleJson {

    private static final Set<String> KEYS = Stream.concat(Arrays.stream(Field.values()).map(Field::key),
            Stream.of(ObjectiveRuleConstants.LEGACY_WRONG_PENALTY_KEY)).collect(Collectors.toSet());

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
                points(node.get(Field.RIGHT_POINTS.key()), fallback.rightPoints()),
                wrongPoints(node, fallback.wrongPoints()),
                bool(node.get(Field.CASE_SENSITIVE.key()), fallback.caseSensitive()),
                enumOf(node.get(Field.WORD_ORDER.key()), ObjectiveRulePolicy.WordOrder.class, fallback.wordOrder()),
                integer(node.get(Field.RIGHT_SCORE.key()), fallback.rightScore()),
                integer(node.get(Field.WRONG_SCORE.key()), fallback.wrongScore()),
                enumOf(node.get(Field.ROUNDING.key()), ScoreRounding.class, fallback.rounding()));
    }

    /** Writes only what differs from the default, so a version's diff names exactly the choices it changed. */
    public static void encode(ObjectNode node, ObjectiveRulePolicy policy) {
        ObjectiveRulePolicy fallback = ObjectiveRulePolicy.DEFAULT;
        if (policy.credit() != fallback.credit()) {
            node.put(Field.CREDIT.key(), policy.credit().name());
        }
        if (!policy.rightPoints().equals(fallback.rightPoints())) {
            node.put(Field.RIGHT_POINTS.key(), policy.rightPoints());
        }
        if (!policy.wrongPoints().equals(fallback.wrongPoints())) {
            node.put(Field.WRONG_POINTS.key(), policy.wrongPoints());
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
        if (policy.rounding() != fallback.rounding()) {
            node.put(Field.ROUNDING.key(), policy.rounding().name());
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

    private static BigDecimal wrongPoints(JsonNode rule, BigDecimal fallback) {
        JsonNode points = rule.get(Field.WRONG_POINTS.key());
        JsonNode legacy = rule.get(ObjectiveRuleConstants.LEGACY_WRONG_PENALTY_KEY);
        if (points != null || legacy == null) {
            return points(points, fallback);
        }
        return BigDecimal.valueOf(ObjectiveRuleConstants.FULL_SCORE)
                .multiply(BigDecimal.valueOf(integer(legacy, 0)));
    }

    private static BigDecimal points(JsonNode node, BigDecimal fallback) {
        if (node == null) {
            return fallback;
        }
        if (!node.isNumber()) {
            throw malformed();
        }
        return node.decimalValue();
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
