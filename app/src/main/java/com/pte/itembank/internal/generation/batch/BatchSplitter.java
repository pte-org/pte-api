package com.pte.itembank.internal.generation.batch;

import com.pte.itembank.internal.generation.domain.BatchRow;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits batch rows into child jobs. Pure: no Spring, no database. Each topic line is one question, in order: the
 * row's first questions take one topic each, topics beyond the count are dropped, and questions beyond the topics
 * get none, so the model picks their topic. Those topic-free questions are cut into as many even jobs as the batch
 * runs at once (60 over 3 runs → 20/20/20; 10 → 4/3/3; 2 → 1/1). Run order ({@code seq}) is continuous across rows,
 * in row order.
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
            int named = Math.min(row.count(), row.topicHints().size());
            for (int topic = 0; topic < named; topic++) {
                children.add(new ChildPlan(rowIndex, children.size(), row.topicHints().get(topic), 1));
            }
            int free = row.count() - named;
            int parts = Math.min(free, lanes);
            for (int part = 0; part < parts; part++) {
                children.add(new ChildPlan(rowIndex, children.size(), null, evenShare(free, parts, part)));
            }
        }
        return children;
    }

    /** The {@code index}-th of {@code parts} near-equal shares of {@code total}; the first ones take the remainder. */
    private static int evenShare(int total, int parts, int index) {
        return total / parts + (index < total % parts ? 1 : 0);
    }
}
