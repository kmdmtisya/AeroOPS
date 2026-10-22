package com.aeroops.flightops;

import com.aeroops.airport.AirportTenant;
import com.aeroops.airport.reference.AirportReferenceData;
import com.aeroops.flights.FlightEventPayload;
import com.aeroops.flights.FlightLeg;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Plain JUnit test — no Spring context, same convention as RiskScorerTest.
 * FlightOpsMetricsService is a pure class; every rule from the "DXB Live Flight
 * Operations Dashboard" request (docs/AEROOPS_EXECUTION_PLAN_PHASE8.md) is exercised
 * directly here, including every case explicitly listed in the request's own
 * verification section: the exact 15-minute OTP boundary, zero-denominator handling,
 * cancelled/diverted exclusion, midnight/date-boundary cohort assignment, and
 * missing-estimate/missing-actual handling.
 */
class FlightOpsMetricsServiceTest {

    private static final String TENANT = "demo-airport";
    private static final String AIRPORT_ICAO = "OMDB";
    private static final ZoneId AIRPORT_ZONE = ZoneId.of("Asia/Dubai");
    private static final Instant NOW = Instant.parse("2026-10-21T12:00:00Z");

    private final FlightOpsMetricsService service = new FlightOpsMetricsService(new AirportReferenceData());

    @Test
    void arrivalOtp_exactly15MinutesLate_isNotOnTime_14MinutesIs() {
        FlightLeg onTime = arrival("F1", sched("10:00"), sched("10:14")); // 14 min — on time
        FlightLeg late = arrival("F2", sched("10:00"), sched("10:15")); // 15 min — not on time

        FlightOpsDashboardView.OtpResult result = FlightOpsMetricsService.computeOtp(List.of(onTime, late), true, false);

        assertThat(result.eligibleCount()).isEqualTo(2);
        assertThat(result.onTimeCount()).isEqualTo(1);
        assertThat(result.onTimePercent()).isEqualTo(50.0);
    }

    @Test
    void arrivalOtp_zeroDenominator_returnsNullNotAFabricatedPercentage() {
        FlightLeg noActualTime = arrivalScheduledOnly("F1", sched("10:00"));

        FlightOpsDashboardView.OtpResult result = FlightOpsMetricsService.computeOtp(List.of(noActualTime), true, false);

        assertThat(result.eligibleCount()).isZero();
        assertThat(result.onTimePercent()).isNull();
        assertThat(result.validTimeCoveragePercent()).isEqualTo(0.0);
    }

    @Test
    void otp_excludesCancelledAndDivertedFromDenominator_butTheyAreNotEligible() {
        FlightLeg onTime = arrival("F1", sched("10:00"), sched("10:05"));
        FlightLeg cancelled = cancelled(arrival("F2", sched("10:00"), sched("10:05")));
        FlightLeg diverted = diverted(arrival("F3", sched("10:00"), sched("10:05")));

        FlightOpsDashboardView.OtpResult result =
                FlightOpsMetricsService.computeOtp(List.of(onTime, cancelled, diverted), true, false);

        // Only the one genuinely on-time, non-cancelled/diverted flight counts anywhere.
        assertThat(result.cohortSizeExcludingCancelledDiverted()).isEqualTo(1);
        assertThat(result.eligibleCount()).isEqualTo(1);
        assertThat(result.onTimeCount()).isEqualTo(1);
        assertThat(result.onTimePercent()).isEqualTo(100.0);
    }

    @Test
    void earlyFlight_isOnTime_signedDelayIsNegative() {
        FlightLeg early = arrival("F1", sched("10:00"), sched("09:45")); // 15 min early

        Long delay = FlightOpsMetricsService.actualDelayMinutes(early, true);

        assertThat(delay).isEqualTo(-15);
        assertThat(FlightOpsMetricsService.isOnTime(delay)).isTrue();
    }

    @Test
    void delayBucket_boundaries_matchSpecExactly() {
        assertThat(FlightOpsMetricsService.bucketOf(0)).isEqualTo(FlightOpsMetricsService.DelayBucket.EARLY_OR_ON_SCHEDULE);
        assertThat(FlightOpsMetricsService.bucketOf(-5)).isEqualTo(FlightOpsMetricsService.DelayBucket.EARLY_OR_ON_SCHEDULE);
        assertThat(FlightOpsMetricsService.bucketOf(1)).isEqualTo(FlightOpsMetricsService.DelayBucket.ONE_TO_14);
        assertThat(FlightOpsMetricsService.bucketOf(14)).isEqualTo(FlightOpsMetricsService.DelayBucket.ONE_TO_14);
        assertThat(FlightOpsMetricsService.bucketOf(15)).isEqualTo(FlightOpsMetricsService.DelayBucket.FIFTEEN_TO_29);
        assertThat(FlightOpsMetricsService.bucketOf(29)).isEqualTo(FlightOpsMetricsService.DelayBucket.FIFTEEN_TO_29);
        assertThat(FlightOpsMetricsService.bucketOf(30)).isEqualTo(FlightOpsMetricsService.DelayBucket.THIRTY_TO_59);
        assertThat(FlightOpsMetricsService.bucketOf(59)).isEqualTo(FlightOpsMetricsService.DelayBucket.THIRTY_TO_59);
        assertThat(FlightOpsMetricsService.bucketOf(60)).isEqualTo(FlightOpsMetricsService.DelayBucket.SIXTY_PLUS);
        assertThat(FlightOpsMetricsService.bucketOf(500)).isEqualTo(FlightOpsMetricsService.DelayBucket.SIXTY_PLUS);
    }

    @Test
    void signedDelayMinutes_neverSubstitutesLandingForIn_orTakeoffForOut() {
        // Both inputs null -> null, never a fabricated zero.
        assertThat(FlightOpsMetricsService.signedDelayMinutes(null, null)).isNull();
        assertThat(FlightOpsMetricsService.signedDelayMinutes(sched("10:00"), null)).isNull();
        assertThat(FlightOpsMetricsService.signedDelayMinutes(null, sched("10:00"))).isNull();
    }

    @Test
    void fullCompute_midnightBoundary_flightStaysInScheduledDayCohort() {
        // Scheduled 23:58 Dubai-local on day 1 (which is 19:58 UTC the same day, since
        // Asia/Dubai is UTC+4), actual arrival rolls into day 2 — the flight must stay in
        // day 1's cohort because cohort membership is fixed by the *scheduled* time.
        // Asia/Dubai is UTC+4, so local time = UTC time + 4h.
        Instant scheduledLocal2358 = Instant.parse("2026-10-20T19:58:00Z"); // 23:58 Asia/Dubai on Oct 20
        Instant actualNextDay = Instant.parse("2026-10-20T20:05:00Z"); // 00:05 Asia/Dubai on Oct 21, 7 min late

        FlightLeg flight = arrival("F1", scheduledLocal2358, actualNextDay);

        AirportTenant airport = airportTenant();
        Instant day1Start = Instant.parse("2026-10-19T20:00:00Z"); // 00:00 Asia/Dubai Oct 20
        Instant day1End = Instant.parse("2026-10-20T20:00:00Z"); // 00:00 Asia/Dubai Oct 21
        FlightOpsQuery query = new FlightOpsQuery(FlightOpsQuery.Direction.ARRIVAL, day1Start, day1End,
                null, null, null, FlightOpsQuery.StatusFilter.ALL);

        FlightOpsDashboardView view = service.compute(List.of(flight), airport, query, NOW);

        assertThat(view.kpis().scheduledArrivals()).isEqualTo(1);
        assertThat(view.kpis().arrivalOtp().eligibleCount()).isEqualTo(1);
        assertThat(view.kpis().arrivalOtp().onTimeCount()).isEqualTo(1); // 7 min late, still on time
    }

    @Test
    void fullCompute_unfinishedPeriod_isMarkedProvisional() {
        FlightLeg flight = arrival("F1", sched("10:00"), sched("10:05"));
        AirportTenant airport = airportTenant();
        FlightOpsQuery query = new FlightOpsQuery(FlightOpsQuery.Direction.ARRIVAL,
                NOW.minusSeconds(3600), NOW.plusSeconds(3600), null, null, null, FlightOpsQuery.StatusFilter.ALL);

        FlightOpsDashboardView view = service.compute(List.of(flight), airport, query, NOW);

        assertThat(view.kpis().arrivalOtp().provisional()).isTrue();
    }

    @Test
    void fullCompute_cancelledAndDivertedFlights_reportedSeparately_notInOtpDenominator() {
        FlightLeg onTime = arrival("F1", sched("10:00"), sched("10:05"));
        FlightLeg cancelledFlight = cancelled(arrival("F2", sched("10:00"), null));
        AirportTenant airport = airportTenant();
        FlightOpsQuery query = fullDayQuery();

        FlightOpsDashboardView view = service.compute(List.of(onTime, cancelledFlight), airport, query, NOW);

        assertThat(view.kpis().cancelledOrDivertedCount()).isEqualTo(1);
        assertThat(view.kpis().arrivalOtp().cohortSizeExcludingCancelledDiverted()).isEqualTo(1);
    }

    @Test
    void fullCompute_routeInsights_enrichKnownCode_fallBackHonestlyForUnknownCode() {
        FlightLeg fromLondon = arrival("F1", sched("10:00"), sched("10:05"), "EGLL", AIRPORT_ICAO);
        FlightLeg fromUnknown = arrival("F2", sched("11:00"), sched("11:05"), "ZZZZ", AIRPORT_ICAO);
        AirportTenant airport = airportTenant();
        FlightOpsQuery query = fullDayQuery();

        FlightOpsDashboardView view = service.compute(List.of(fromLondon, fromUnknown), airport, query, NOW);

        var london = view.topOriginsForArrivals().stream().filter(r -> r.icaoCode().equals("EGLL")).findFirst().orElseThrow();
        assertThat(london.city()).isEqualTo("London");
        assertThat(london.country()).isEqualTo("United Kingdom");

        var unknown = view.topOriginsForArrivals().stream().filter(r -> r.icaoCode().equals("ZZZZ")).findFirst().orElseThrow();
        assertThat(unknown.city()).isNull();
        assertThat(unknown.country()).isNull();
    }

    @Test
    void fullCompute_missingTimeAfterScheduled_appearsAsException() {
        FlightLeg overdueNoTimes = arrivalScheduledOnly("F1", NOW.minusSeconds(3600));
        AirportTenant airport = airportTenant();
        FlightOpsQuery query = fullDayQuery();

        FlightOpsDashboardView view = service.compute(List.of(overdueNoTimes), airport, query, NOW);

        assertThat(view.exceptions()).hasSize(1);
        assertThat(view.exceptions().get(0).severity()).isEqualTo("MISSING_TIME");
        assertThat(view.exceptions().get(0).reason()).contains("no actual or estimated on-block time");
    }

    @Test
    void fullCompute_sourceSystemsPresent_reflectsActualDataSources() {
        FlightLeg flight = arrival("F1", sched("10:00"), sched("10:05"));
        AirportTenant airport = airportTenant();
        FlightOpsQuery query = fullDayQuery();

        FlightOpsDashboardView view = service.compute(List.of(flight), airport, query, NOW);

        assertThat(view.sourceSystemsPresent()).containsExactly("SIMULATED_AOCC");
    }

    // --- fixtures ------------------------------------------------------------------------

    private FlightOpsQuery fullDayQuery() {
        Instant start = FlightOpsMetricsService.startOfDay(NOW, AIRPORT_ZONE);
        return new FlightOpsQuery(FlightOpsQuery.Direction.ALL, start, start.plusSeconds(86_400),
                null, null, null, FlightOpsQuery.StatusFilter.ALL);
    }

    private static AirportTenant airportTenant() {
        AirportTenant airport = newAirportTenant();
        setField(airport, "id", TENANT);
        setField(airport, "icaoCode", AIRPORT_ICAO);
        setField(airport, "iataCode", "DXB");
        setField(airport, "name", "Dubai International Airport");
        setField(airport, "timezone", "Asia/Dubai");
        return airport;
    }

    private static Instant sched(String hhmm) {
        return Instant.parse("2026-10-21T" + hhmm + ":00Z");
    }

    private FlightLeg arrival(String externalId, Instant scheduled, Instant actual) {
        return arrival(externalId, scheduled, actual, "EGLL", AIRPORT_ICAO);
    }

    private FlightLeg arrival(String externalId, Instant scheduled, Instant actual, String origin, String destination) {
        FlightEventPayload payload = new FlightEventPayload(
                externalId, "UAE", "1", LocalDate.of(2026, 10, 21), origin, destination,
                scheduled, null, actual, null, null, null, "ON_BLOCK");
        return FlightLeg.createFromEvent(UUID.randomUUID(), TENANT, "SIMULATED_AOCC", payload, NOW);
    }

    private FlightLeg arrivalScheduledOnly(String externalId, Instant scheduled) {
        FlightEventPayload payload = new FlightEventPayload(
                externalId, "UAE", "1", LocalDate.of(2026, 10, 21), "EGLL", AIRPORT_ICAO,
                scheduled, null, null, null, null, null, "SCHEDULED");
        return FlightLeg.createFromEvent(UUID.randomUUID(), TENANT, "SIMULATED_AOCC", payload, NOW);
    }

    private FlightLeg cancelled(FlightLeg flight) {
        setField(flight, "cancelled", true);
        return flight;
    }

    private FlightLeg diverted(FlightLeg flight) {
        setField(flight, "diverted", true);
        return flight;
    }

    private static AirportTenant newAirportTenant() {
        try {
            var constructor = AirportTenant.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
