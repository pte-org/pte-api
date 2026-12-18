package com.pte.itembank.internal.generation.batch;

import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.internal.generation.batch.BatchSplitter.ChildPlan;
import com.pte.itembank.internal.generation.domain.BatchRow;
import com.pte.itembank.internal.generation.domain.ImageKind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BatchSplitterTest {

    private static BatchRow row(int count, String... hints) {
        return new BatchRow("MC_READING_SINGLE", CefrLevel.B2, count, List.of(hints), ImageKind.AUTO);
    }

    @Test
    void oneQuestionIsOneChild() {
        assertThat(BatchSplitter.split(List.of(row(1)), 3))
                .containsExactly(new ChildPlan(0, 0, null, 1));
    }

    @Test
    void aRowIsCutIntoAsManyEvenJobsAsTheBatchRunsAtOnce() {
        assertThat(BatchSplitter.split(List.of(row(60)), 3)).extracting(ChildPlan::count).containsExactly(20, 20, 20);
        assertThat(BatchSplitter.split(List.of(row(10)), 3)).extracting(ChildPlan::count).containsExactly(4, 3, 3);
        assertThat(BatchSplitter.split(List.of(row(2)), 3)).extracting(ChildPlan::count).containsExactly(1, 1);
    }

    @Test
    void eachTopicLineIsOneQuestionInOrder() {
        List<ChildPlan> children = BatchSplitter.split(List.of(row(3, "a", "b", "c")), 2);

        assertThat(children).extracting(ChildPlan::topicHint).containsExactly("a", "b", "c");
        assertThat(children).extracting(ChildPlan::count).containsExactly(1, 1, 1);
    }

    @Test
    void topicsBeyondTheCountAreDropped() {
        assertThat(BatchSplitter.split(List.of(row(2, "a", "b", "c")), 3))
                .extracting(ChildPlan::topicHint).containsExactly("a", "b");
    }

    @Test
    void questionsBeyondTheTopicsGetNoTopicAndShareTheRuns() {
        List<ChildPlan> children = BatchSplitter.split(List.of(row(7, "a", "b")), 2);

        assertThat(children).extracting(ChildPlan::topicHint).containsExactly("a", "b", null, null);
        assertThat(children).extracting(ChildPlan::count).containsExactly(1, 1, 3, 2);
    }

    @Test
    void parallelRunsBelowOneCountAsOne() {
        assertThat(BatchSplitter.split(List.of(row(7)), 0)).extracting(ChildPlan::count).containsExactly(7);
    }

    @Test
    void runOrderIsContinuousAcrossRowsInRowOrder() {
        List<ChildPlan> children = BatchSplitter.split(List.of(row(12), row(3, "x")), 2);

        assertThat(children).extracting(ChildPlan::seq).containsExactly(0, 1, 2, 3, 4);
        assertThat(children).extracting(ChildPlan::rowIndex).containsExactly(0, 0, 1, 1, 1);
        assertThat(children.stream().mapToInt(ChildPlan::count).sum()).isEqualTo(15);
    }
}
