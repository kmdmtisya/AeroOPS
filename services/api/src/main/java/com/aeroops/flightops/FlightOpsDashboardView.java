package com.aeroops.flightops;

import java.time.Instant;
import java.util.List;

/**
 * Full response shape for {@code GET /v1/dashboard/flight-ops} — see
 * {@link FlightOpsMetricsService} for how every number here is derived, and
 * docs/AEROOPS_EXECUTION_PLAN_PHASE8.md for the formulas spelled out in full.
 */
public record FlightOpsDashboardView(
        AirportSummary airport,
        Instant generatedAt,
        Instant rangeStart,
        Instant rangeEnd,
        List<String> sourceSystemsPresent,
        KpiSummary kpis,
        List<HourlyTrafficPoint> hourlyTraffic,
        DelayDistribution actualDelayDistribution,
        DelayDistribution expectedDelayDistribution,
        List<OtpTrendPoint> otpTrend,
        List<RouteInsightEntry> topOriginsForArrivals,
        List<RouteInsightEntry> topDestinationsForDepartures,
        List<ExceptionEntry> exceptions
) {

    public record AirportSummary(String icaoCode, String iataCode, String name, String timezone) {
    }

    /**
     * The six KPI-strip numbers. {@code arrivalOtp}/{@code departureOtp} carry their own
     * null-when-zero-denominator handling — see {@link OtpResult}.
     */
    public record KpiSummary(
            long scheduledArrivals,
            long scheduledDepartures,
            OtpResult arrivalOtp,
            OtpResult departureOtp,
            long flightsWithCurrentDelayIndication,
            long cancelledOrDivertedCount
    ) {
    }

    /**
     * {@code onTimePercent} is {@code null} (→ "Not available") whenever
     * {@code eligibleCount} is 0 — never a fabricated 0% or 100%. {@code
     * validTimeCoveragePercent} answers "how much of the cohort actually has the times
     * needed to compute this," so a 100%-of-2-flights result is visibly thin rather than
     * indistinguishable from a 100%-of-200-flights one. {@code provisional} is true
     * whenever the queried range extends into the future relative to generation time —
     * the result reflects only flights with recorded actuals so far, not a final count.
     */
    public record OtpResult(
            Double onTimePercent,
            long onTimeCount,
            long eligibleCount,
            long cohortSizeExcludingCancelledDiverted,
            Double validTimeCoveragePercent,
            boolean provisional
    ) {
        public static OtpResult empty(boolean provisional) {
            return new OtpResult(null, 0, 0, 0, null, provisional);
        }
    }

    /** {@code hour} is 0-23, airport-local, aggregated across every day in the selected
     * range (matches the existing ArrivalsDeparturesChart's hour-of-day convention, moved
     * server-side) — not a real per-day timeline (see {@link OtpTrendPoint} for that). */
    public record HourlyTrafficPoint(
            int hour,
            long scheduledArrivals,
            long scheduledDepartures,
            long actualArrivals,
            long actualDepartures
    ) {
    }

    /** Five fixed buckets plus a {@code missing} count held outside them (never silently
     * dropped) — see {@link FlightOpsMetricsService#ON_TIME_THRESHOLD_MINUTES} and the
     * bucket boundaries documented on {@link FlightOpsMetricsService#delayBucket}. */
    public record DelayDistribution(
            long earlyOrOnSchedule,
            long oneTo14,
            long fifteenTo29,
            long thirtyTo59,
            long sixtyPlus,
            long missing
    ) {
    }

    /** A real timeline point (not hour-of-day) — hourly buckets when the selected range
     * spans 48 hours or less, daily buckets otherwise, per the request's own "by hour or
     * day depending on the selected range" instruction. */
    public record OtpTrendPoint(
            Instant bucketStart,
            String label,
            OtpResult arrivalOtp,
            OtpResult departureOtp
    ) {
    }

    public record RouteInsightEntry(
            String icaoCode,
            String iataCode,
            String name,
            String city,
            String country,
            long flightCount
    ) {
    }

    /** {@code severity} is derived purely from delay magnitude/cancellation status —
     * never a fabricated cause. {@code reason} names the specific missing-data condition
     * when relevant (e.g. "no actual on-block time recorded yet"), also never invented. */
    public record ExceptionEntry(
            String flightId,
            String carrier,
            String flightNumber,
            String origin,
            String destination,
            String severity,
            Long actualDelayMinutes,
            Long expectedDelayMinutes,
            String sourceSystem,
            boolean stale,
            String reason
    ) {
    }
}
