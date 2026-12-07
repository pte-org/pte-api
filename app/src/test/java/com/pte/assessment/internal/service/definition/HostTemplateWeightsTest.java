package com.pte.assessment.internal.service.definition;

import com.pte.assessment.domain.ExamDefinitionItem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HostTemplateWeightsTest {

    private static ExamDefinitionItem item(String speaking, String listening) {
        ExamDefinitionItem item = new ExamDefinitionItem();
        item.setSpeakingWeight(new BigDecimal(speaking));
        item.setListeningWeight(new BigDecimal(listening));
        return item;
    }

    @Test
    void aColumnLeftShortIsScaledBackToExactly100KeepingTheProportions() {
        // Repeat Sentence (20 Speaking, 19 Listening) was left out.
        List<ExamDefinitionItem> items = List.of(item("14", "0"), item("34", "0"), item("11", "10"), item("13", "15"),
                item("8", "0"), item("0", "56"));

        HostTemplateWeights.rebalance(items);

        assertThat(items.stream().map(ExamDefinitionItem::getSpeakingWeight).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("100");
        assertThat(items.stream().map(ExamDefinitionItem::getListeningWeight).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("100");
        assertThat(items.get(0).getSpeakingWeight()).isEqualByComparingTo("17.50");
        assertThat(items.get(5).getSpeakingWeight()).isEqualByComparingTo("0");
    }

    @Test
    void aColumnWithNoWeightOrAlreadyAt100IsLeftAlone() {
        List<ExamDefinitionItem> items = List.of(item("60", "0"), item("40", "0"));

        HostTemplateWeights.rebalance(items);

        assertThat(items.get(0).getSpeakingWeight()).isEqualByComparingTo("60");
        assertThat(items.get(0).getListeningWeight()).isEqualByComparingTo("0");
    }
}
