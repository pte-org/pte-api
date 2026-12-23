package com.pte.overview.internal.service;

import com.pte.overview.internal.constant.OverviewConstants;
import com.pte.overview.internal.dto.response.DashboardMeta;
import com.pte.overview.internal.exception.InvalidDashboardWindowException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * Validated dashboard window. The current period is {@code [start, end)} and the comparison
 * period is {@code [previousStart, previousEnd)}: by default the equally long stretch right before
 * {@code start}, or with {@link DashboardCompare#SAME_PERIOD_LAST_YEAR} the same calendar span one
 * year earlier (in the bucket zone, so 29 February falls back to the 28th). A preset window is rolling and
 * anchored at the injected clock; a custom window covers whole calendar days
 * {@code from..to} (inclusive) in the bucket zone, cut at "now" when {@code to} is today.
 * {@code cacheToken} is the window's identity inside cache keys ("30" or "2026-01-01_2026-03-31").
 */
public record DashboardWindow(int days, Instant previousStart, Instant previousEnd, Instant start, Instant end,
        boolean custom, DashboardCompare compare, String cacheToken) {

    /** Preset-only parse, kept for callers that never accept a custom range. */
    public static DashboardWindow parse(String raw, Clock clock) {
        return parse(raw, null, null, null, clock);
    }

    /** Window without a comparison choice: the previous period. */
    public static DashboardWindow parse(String rawDays, String rawFrom, String rawTo, Clock clock) {
        return parse(rawDays, rawFrom, rawTo, null, clock);
    }

    /**
     * Parses the raw request values. {@code from}/{@code to} must come together, as ISO dates,
     * and never together with {@code windowDays}. Without them the preset rules apply: null or
     * blank selects the default, anything other than 7, 30 or 90 is rejected. Every value is
     * read as text so a malformed one is a 400, not a type-mismatch 500.
     */
    public static DashboardWindow parse(String rawDays, String rawFrom, String rawTo, String rawCompare,
            Clock clock) {
        DashboardCompare compare = DashboardCompare.parse(rawCompare);
        boolean hasFrom = !isBlank(rawFrom);
        boolean hasTo = !isBlank(rawTo);
        if (hasFrom || hasTo) {
            if (!hasFrom || !hasTo || !isBlank(rawDays)) {
                throw new InvalidDashboardWindowException();
            }
            return ofRange(parseDate(rawFrom), parseDate(rawTo), clock.instant()).comparedWith(compare);
        }
        return of(parseDays(rawDays), clock.instant()).comparedWith(compare);
    }

    public static DashboardWindow of(int days, Instant now) {
        Duration length = Duration.ofDays(days);
        Instant start = now.minus(length);
        return new DashboardWindow(days, start.minus(length), start, start, now, false,
                DashboardCompare.PREVIOUS_PERIOD, String.valueOf(days));
    }

    /** Whole days {@code from..to} in the bucket zone; rejects reversed, future or over-long ranges. */
    public static DashboardWindow ofRange(LocalDate from, LocalDate to, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, OverviewConstants.BUCKET_ZONE_ID);
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (from.isAfter(to) || to.isAfter(today) || days > OverviewConstants.MAX_CUSTOM_WINDOW_DAYS) {
            throw new InvalidDashboardWindowException();
        }
        Instant start = from.atStartOfDay(OverviewConstants.BUCKET_ZONE_ID).toInstant();
        Instant dayAfterTo = to.plusDays(1).atStartOfDay(OverviewConstants.BUCKET_ZONE_ID).toInstant();
        Instant end = dayAfterTo.isAfter(now) ? now : dayAfterTo;
        Instant previousStart = start.minus(Duration.between(start, end));
        return new DashboardWindow((int) days, previousStart, start, start, end, true,
                DashboardCompare.PREVIOUS_PERIOD, from + "_" + to);
    }

    /** This window compared with {@code target}; the cache token gains a suffix for anything but the default. */
    public DashboardWindow comparedWith(DashboardCompare target) {
        if (target == compare) {
            return this;
        }
        if (target == DashboardCompare.PREVIOUS_PERIOD) {
            Instant before = start.minus(Duration.between(start, end));
            return new DashboardWindow(days, before, start, start, end, custom, target, baseToken());
        }
        return new DashboardWindow(days, yearBefore(start), yearBefore(end), start, end, custom, target,
                baseToken() + "~" + target.param());
    }

    private String baseToken() {
        int suffix = cacheToken.indexOf('~');
        return suffix < 0 ? cacheToken : cacheToken.substring(0, suffix);
    }

    private static Instant yearBefore(Instant instant) {
        return instant.atZone(OverviewConstants.BUCKET_ZONE_ID).minusYears(1).toInstant();
    }

    /**
     * Instant whose calendar month is the last bucket of a monthly series. A custom window ends
     * at an exclusive midnight, so its anchor steps back into the last selected day.
     */
    public Instant seriesAnchor() {
        return custom ? end.minusNanos(1) : end;
    }

    /** Response metadata echoing this window. */
    public DashboardMeta meta(Instant generatedAt) {
        return new DashboardMeta(generatedAt, days, start, end, OverviewConstants.BUCKET_ZONE, custom, compare.name(),
                previousStart, previousEnd);
    }

    private static int parseDays(String raw) {
        int days = OverviewConstants.DEFAULT_WINDOW_DAYS;
        if (!isBlank(raw)) {
            try {
                days = Integer.parseInt(raw.trim());
            } catch (NumberFormatException ex) {
                throw new InvalidDashboardWindowException();
            }
        }
        if (!OverviewConstants.ALLOWED_WINDOW_DAYS.contains(days)) {
            throw new InvalidDashboardWindowException();
        }
        return days;
    }

    private static LocalDate parseDate(String raw) {
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new InvalidDashboardWindowException();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
