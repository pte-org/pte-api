package com.pte.itembank.internal.generation.domain;

import java.util.EnumSet;
import java.util.Set;

/** Lifecycle of a generation batch. The terminal status is recomputed from its children, never counted up. */
public enum BatchStatus {
    QUEUED, RUNNING, CANCELLING, PAUSING, PAUSED, COMPLETED, PARTIALLY_COMPLETED, FAILED, CANCELLED;

    /**
     * Mirrors the one-open-batch-per-requester partial unique index. A paused batch stays open: it keeps the
     * requester's one open batch until it is resumed or cancelled.
     */
    public static final Set<BatchStatus> OPEN = EnumSet.of(QUEUED, RUNNING, CANCELLING, PAUSING, PAUSED);
    /** Stopping or stopped: no child is promoted. */
    public static final Set<BatchStatus> HALTED = EnumSet.of(PAUSING, PAUSED);
    public static final Set<BatchStatus> TERMINAL = EnumSet.of(COMPLETED, PARTIALLY_COMPLETED, FAILED, CANCELLED);
}
