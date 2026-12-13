package com.pte.reporting;

import java.math.RoundingMode;

/** How the result of a skill score formula becomes the whole number shown on a report. */
public enum ScoreRounding {
    HALF_UP(RoundingMode.HALF_UP),
    HALF_EVEN(RoundingMode.HALF_EVEN),
    FLOOR(RoundingMode.FLOOR),
    CEILING(RoundingMode.CEILING);

    private final RoundingMode mode;

    ScoreRounding(RoundingMode mode) {
        this.mode = mode;
    }

    public RoundingMode mode() {
        return mode;
    }
}
