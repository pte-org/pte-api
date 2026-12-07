package com.pte.assessment.internal.service.definition;

import com.pte.assessment.domain.ExamDefinitionItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Shares out the weight of task types left out of a host's copy of the default: every skill column that still has
 * weight is scaled back to exactly 100, keeping the proportions between the remaining task types.
 */
final class HostTemplateWeights {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private HostTemplateWeights() {
    }

    /**
     * Copies the items whose task type is still in use, shares out the weight of those left out, and numbers the
     * copies from 1.
     */
    static List<ExamDefinitionItem> keepActive(List<ExamDefinitionItem> items, Predicate<ExamDefinitionItem> active,
            UnaryOperator<ExamDefinitionItem> copy) {
        List<ExamDefinitionItem> kept = items.stream().filter(active).map(copy).toList();
        if (kept.size() < items.size()) {
            rebalance(kept);
        }
        for (int index = 0; index < kept.size(); index++) {
            kept.get(index).setSequence(index + 1);
        }
        return kept;
    }

    static void rebalance(List<ExamDefinitionItem> items) {
        scale(items, ExamDefinitionItem::getSpeakingWeight, ExamDefinitionItem::setSpeakingWeight);
        scale(items, ExamDefinitionItem::getWritingWeight, ExamDefinitionItem::setWritingWeight);
        scale(items, ExamDefinitionItem::getReadingWeight, ExamDefinitionItem::setReadingWeight);
        scale(items, ExamDefinitionItem::getListeningWeight, ExamDefinitionItem::setListeningWeight);
    }

    private static void scale(List<ExamDefinitionItem> items, Function<ExamDefinitionItem, BigDecimal> weight,
            BiConsumer<ExamDefinitionItem, BigDecimal> setWeight) {
        BigDecimal total = items.stream().map(weight).map(HostTemplateWeights::orZero)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() == 0 || total.compareTo(HUNDRED) == 0) {
            return;
        }
        BigDecimal scaledTotal = BigDecimal.ZERO;
        for (ExamDefinitionItem item : items) {
            BigDecimal scaled = orZero(weight.apply(item)).multiply(HUNDRED).divide(total, 2, RoundingMode.HALF_UP);
            setWeight.accept(item, scaled);
            scaledTotal = scaledTotal.add(scaled);
        }
        // Rounding can leave a cent over or under; the heaviest task type absorbs it so the column is exactly 100.
        BigDecimal residual = HUNDRED.subtract(scaledTotal);
        if (residual.signum() != 0) {
            items.stream().max(Comparator.comparing(item -> orZero(weight.apply(item))))
                    .ifPresent(heaviest -> setWeight.accept(heaviest, orZero(weight.apply(heaviest)).add(residual)));
        }
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
