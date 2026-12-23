package com.pte.overview.internal.service;

import com.pte.overview.internal.exception.InvalidDashboardWindowException;

/**
 * What a dashboard period is compared with. {@code PREVIOUS_PERIOD} is the equally long stretch right
 * before it; {@code SAME_PERIOD_LAST_YEAR} is the same calendar days one year earlier, which removes
 * seasonality (exam seasons, holidays) from the comparison.
 */
public enum DashboardCompare {
    PREVIOUS_PERIOD("previous"),
    SAME_PERIOD_LAST_YEAR("year");

    private final String param;

    DashboardCompare(String param) {
        this.param = param;
    }

    /** The {@code compare} request value; null or blank selects the previous period. */
    public static DashboardCompare parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return PREVIOUS_PERIOD;
        }
        for (DashboardCompare compare : values()) {
            if (compare.param.equals(raw.trim())) {
                return compare;
            }
        }
        throw new InvalidDashboardWindowException();
    }

    public String param() {
        return param;
    }
}
