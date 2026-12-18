package com.pte.shared.formula;

import java.math.RoundingMode;

/** How the result of a score formula becomes the whole number shown on a report. */
public enum ScoreRounding {
    HALF_UP(RoundingMode.HALF_UP),
    HALF_DOWN(RoundingMode.HALF_DOWN);

    private final RoundingMode mode;

    ScoreRounding(RoundingMode mode) {
        this.mode = mode;
    }

    public RoundingMode mode() {
        return mode;
    }
}
