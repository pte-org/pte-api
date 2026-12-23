package com.pte.overview.internal.service;

import com.pte.overview.internal.constant.OverviewConstants;
import com.pte.overview.internal.exception.InvalidDashboardWindowException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DashboardWindowTest {

    private static final Instant NOW = Instant.parse("2026-10-13T03:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @ParameterizedTest
    @ValueSource(ints = {7, 30, 90})
    void acceptsTheThreeSupportedWindows(int days) {
        DashboardWindow window = DashboardWindow.parse(String.valueOf(days), CLOCK);

        assertThat(window.days()).isEqualTo(days);
        assertThat(window.end()).isEqualTo(NOW);
        assertThat(window.start()).isEqualTo(NOW.minus(Duration.ofDays(days)));
        assertThat(window.previousStart()).isEqualTo(NOW.minus(Duration.ofDays(2L * days)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void missingOrBlankValueSelectsTheDefaultOfThirtyDays(String raw) {
        assertThat(DashboardWindow.parse(raw, CLOCK).days()).isEqualTo(30);
        assertThat(OverviewConstants.DEFAULT_WINDOW_DAYS).isEqualTo(30);
    }

    @Test
    void surroundingWhitespaceIsTolerated() {
        assertThat(DashboardWindow.parse(" 7 ", CLOCK).days()).isEqualTo(7);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1", "6", "8", "14", "29", "31", "60", "91", "365", "-7", "-30", "abc", "7d", "7.0",
            "7,0", "1e1", "0x1E", "NaN", "99999999999", "+7+", "7 7"})
    void anythingOutsideTheSupportedSetIsRejectedWithTheStableErrorCode(String raw) {
        assertThatThrownBy(() -> DashboardWindow.parse(raw, CLOCK))
                .isInstanceOfSatisfying(InvalidDashboardWindowException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("INVALID_DASHBOARD_WINDOW");
                    assertThat(ex.getCode()).isEqualTo(OverviewConstants.INVALID_DASHBOARD_WINDOW);
                });
    }

    @Test
    void currentAndPreviousPeriodsAreContiguousAndEquallyLong() {
        DashboardWindow window = DashboardWindow.parse("30", CLOCK);

        assertThat(Duration.between(window.previousStart(), window.start()))
                .isEqualTo(Duration.between(window.start(), window.end()))
                .isEqualTo(Duration.ofDays(30));
    }

    @Test
    void windowIsAnchoredToTheInjectedClockNotToWallTime() {
        Instant later = NOW.plus(Duration.ofDays(5));

        DashboardWindow window = DashboardWindow.parse("7", Clock.fixed(later, ZoneOffset.UTC));

        assertThat(window.end()).isEqualTo(later);
        assertThat(window.start()).isEqualTo(later.minus(Duration.ofDays(7)));
    }

    @Test
    void supportedSetIsExactlySevenThirtyNinety() {
        assertThat(OverviewConstants.ALLOWED_WINDOW_DAYS).containsExactlyInAnyOrder(7, 30, 90);
    }

    // ---- custom from..to ----
    // NOW is 2026-10-13T03:00Z = 10:00 on 2026-10-13 in Asia/Ho_Chi_Minh.

    @Test
    void aPastCustomRangeCoversWholeVietnamDaysAndAnEquallyLongPreviousPeriod() {
        DashboardWindow window = DashboardWindow.parse(null, "2026-09-01", "2026-09-30", CLOCK);

        assertThat(window.custom()).isTrue();
        assertThat(window.days()).isEqualTo(30);
        assertThat(window.start()).isEqualTo(Instant.parse("2026-08-31T17:00:00Z"));
        assertThat(window.end()).isEqualTo(Instant.parse("2026-09-30T17:00:00Z"));
        assertThat(Duration.between(window.previousStart(), window.start()))
                .isEqualTo(Duration.between(window.start(), window.end()));
        assertThat(window.cacheToken()).isEqualTo("2026-09-01_2026-09-30");
    }

    @Test
    void aRangeEndingTodayIsCutAtNow() {
        DashboardWindow window = DashboardWindow.parse(null, "2026-10-01", "2026-10-13", CLOCK);

        assertThat(window.end()).isEqualTo(NOW);
        assertThat(window.days()).isEqualTo(13);
    }

    @Test
    void aSingleDayIsAValidRange() {
        DashboardWindow window = DashboardWindow.parse(null, "2026-10-12", "2026-10-12", CLOCK);

        assertThat(Duration.between(window.start(), window.end())).isEqualTo(Duration.ofDays(1));
    }

    @Test
    void theLongestRangeIsOneLeapYear() {
        assertThat(DashboardWindow.parse(null, "2025-10-13", "2026-10-13", CLOCK).days()).isEqualTo(366);
        assertThatThrownBy(() -> DashboardWindow.parse(null, "2025-10-12", "2026-10-13", CLOCK))
                .isInstanceOf(InvalidDashboardWindowException.class);
    }

    @Test
    void presetsKeepTheirRollingShapeAndTheirNumericCacheToken() {
        DashboardWindow window = DashboardWindow.parse("7", null, null, CLOCK);

        assertThat(window.custom()).isFalse();
        assertThat(window.cacheToken()).isEqualTo("7");
        assertThat(window.seriesAnchor()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(nullValues = "null", value = {
            "null, 2026-09-01, null",
            "null, null, 2026-09-30",
            "30, 2026-09-01, 2026-09-30",
            "null, 2026-09-30, 2026-09-01",
            "null, 2026-10-01, 2026-10-14",
            "null, 2026-9-1, 2026-09-30",
            "null, 2026-02-30, 2026-03-01",
            "null, yesterday, today"})
    void malformedReversedFutureOrMixedRangesAreRejected(String days, String from, String to) {
        assertThatThrownBy(() -> DashboardWindow.parse(days, from, to, CLOCK))
                .isInstanceOfSatisfying(InvalidDashboardWindowException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(OverviewConstants.INVALID_DASHBOARD_WINDOW));
    }

    @Test
    void aCustomSeriesStopsAtTheWindowEndInsideItsLastMonth() {
        DashboardWindow window = DashboardWindow.parse(null, "2026-06-01", "2026-06-15", CLOCK);

        java.util.List<Instant> boundaries = MonthBuckets.boundaries(window, OverviewConstants.BUCKET_ZONE_ID, 12);

        assertThat(boundaries).hasSize(13).isSorted();
        assertThat(boundaries.get(11)).isEqualTo(Instant.parse("2026-05-31T17:00:00Z"));
        assertThat(boundaries.get(12)).isEqualTo(window.end());
    }

    // ---- comparison ----

    @Test
    void theDefaultComparisonIsTheEquallyLongStretchRightBefore() {
        DashboardWindow window = DashboardWindow.parse("30", null, null, null, CLOCK);

        assertThat(window.compare()).isEqualTo(DashboardCompare.PREVIOUS_PERIOD);
        assertThat(window.previousEnd()).isEqualTo(window.start());
        assertThat(window.cacheToken()).isEqualTo("30");
    }

    @Test
    void sameDaysLastYearShiftsBothEndsByOneCalendarYear() {
        DashboardWindow window = DashboardWindow.parse(null, "2026-09-01", "2026-09-30", "year", CLOCK);

        assertThat(window.compare()).isEqualTo(DashboardCompare.SAME_PERIOD_LAST_YEAR);
        assertThat(window.previousStart()).isEqualTo(Instant.parse("2025-08-31T17:00:00Z"));
        assertThat(window.previousEnd()).isEqualTo(Instant.parse("2025-09-30T17:00:00Z"));
        assertThat(window.cacheToken()).isEqualTo("2026-09-01_2026-09-30~year");
    }

    @Test
    void aRollingPresetComparedWithLastYearKeepsItsLength() {
        DashboardWindow window = DashboardWindow.parse("7", null, null, "year", CLOCK);

        assertThat(Duration.between(window.previousStart(), window.previousEnd()))
                .isEqualTo(Duration.ofDays(7));
        assertThat(window.previousEnd()).isEqualTo(Instant.parse("2025-10-13T03:00:00Z"));
    }

    @Test
    void the29thOfFebruaryFallsBackToThe28th() {
        Clock march2028 = Clock.fixed(Instant.parse("2028-03-10T03:00:00Z"), ZoneOffset.UTC);

        DashboardWindow window = DashboardWindow.parse(null, "2028-02-29", "2028-02-29", "year", march2028);

        // 2028-02-29 00:00 in Asia/Ho_Chi_Minh is 2028-02-28T17:00Z; a year earlier is 2027-02-28 00:00 local.
        assertThat(window.previousStart()).isEqualTo(Instant.parse("2027-02-27T17:00:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"month", "YEAR", "prev", "1"})
    void anUnknownComparisonIsRejected(String raw) {
        assertThatThrownBy(() -> DashboardWindow.parse("30", null, null, raw, CLOCK))
                .isInstanceOf(InvalidDashboardWindowException.class);
    }
}
