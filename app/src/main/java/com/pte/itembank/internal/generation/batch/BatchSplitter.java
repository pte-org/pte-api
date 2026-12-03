package com.pte.itembank.internal.generation.batch;

import com.pte.itembank.internal.generation.domain.BatchRow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Splits batch rows into child jobs. Pure: no Spring, no database. A row's questions are spread over its topics as
 * evenly as possible (25 over three topics → 9/8/8), then each topic group is cut into as many even jobs as the batch
 * runs at once, so the group fills every parallel run (60 over 3 runs → 20/20/20; 10 → 4/3/3; 2 → 1/1). Run order
 * ({@code seq}) is continuous across rows, in row order.
 */
public final class BatchSplitter {

    /** One child job to create. {@code topicHint} is null for a row without topics. */
    public record ChildPlan(int rowIndex, int seq, String topicHint, int count) {
    }

    private BatchSplitter() {
    }

    /** @param parallelRuns the jobs of one batch that run at once; below 1 counts as 1 */
    public static List<ChildPlan> split(List<BatchRow> rows, int parallelRuns) {
        int lanes = Math.max(1, parallelRuns);
        List<ChildPlan> children = new ArrayList<>();
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            BatchRow row = rows.get(rowIndex);
            List<String> topics = row.topicHints().isEmpty()
                    ? Collections.singletonList(null) : row.topicHints();
            for (int topic = 0; topic < topics.size(); topic++) {
                int groupCount = evenShare(row.count(), topics.size(), topic);
                int parts = Math.min(groupCount, lanes);
                for (int part = 0; part < parts; part++) {
                    children.add(new ChildPlan(rowIndex, children.size(), topics.get(topic),
                            evenShare(groupCount, parts, part)));
                }
            }
        }
        return children;
    }

    /** The {@code index}-th of {@code parts} near-equal shares of {@code total}; the first ones take the remainder. */
    private static int evenShare(int total, int parts, int index) {
        return total / parts + (index < total % parts ? 1 : 0);
    }
}
