package com.aeroops.flightops;

import com.aeroops.airport.AirportTenant;
import com.aeroops.airport.reference.AirportInfo;
import com.aeroops.airport.reference.AirportReferenceData;
import com.aeroops.flights.FlightLeg;
import com.aeroops.flightops.FlightOpsDashboardView.AirportSummary;
import com.aeroops.flightops.FlightOpsDashboardView.DelayDistribution;
import com.aeroops.flightops.FlightOpsDashboardView.ExceptionEntry;
import com.aeroops.flightops.FlightOpsDashboardView.HourlyTrafficPoint;
import com.aeroops.flightops.FlightOpsDashboardView.KpiSummary;
import com.aeroops.flightops.FlightOpsDashboardView.OtpResult;
import com.aeroops.flightops.FlightOpsDashboardView.OtpTrendPoint;
import com.aeroops.flightops.FlightOpsDashboardView.RouteInsightEntry;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Every formula behind {@code GET /v1/dashboard/flight-ops}, deliberately a plain class
 * with no Spring/DB dependency beyond the (also-pure) {@link AirportReferenceData} lookup —
 * same convention as {@code com.aeroops.risk.RiskScorer}: every input (including {@code
 * now}) is passed in explicitly so every rule here is independently unit-testable. See
 * docs/AEROOPS_EXECUTION_PLAN_PHASE8.md for the formulas spelled out against the original
 * request's own wording.
 *
 * <p>Core rules, stated once here rather than scattered: OTP uses only block (IN/OUT)
 * times, never runway (ON/OFF) times; "on time" is a signed delay strictly less than
 * {@link #ON_TIME_THRESHOLD_MINUTES}; a flight's reporting cohort is fixed by its
 * *scheduled* time falling in the queried range — an estimate changing later never moves a
 * flight into a different cohort; cancelled/diverted flights are excluded from every OTP
 * denominator and reported separately; a zero denominator always yields {@code null} ("Not
 * available"), never a fabricated percentage.
 */
public class FlightOpsMetricsService {

    public static final int ON_TIME_THRESHOLD_MINUTES = 15;
    /** Mirrors apps/web/src/format.ts's STALENESS_THRESHOLD_MS and RiskScorer's own copy
     * of the same constant — kept as a third independent copy deliberately, per this
     * project's existing precedent, rather than introducing a shared-constants module for
     * one five-minute number. */
    private static final long STALE_THRESHOLD_MS = 5 * 60 * 1000;
    private static final int MAX_EXCEPTIONS = 25;
    private static final int MAX_ROUTE_INSIGHTS = 10;

    private final AirportReferenceData referenceData;

    public FlightOpsMetricsService(AirportReferenceData referenceData) {
        this.referenceData = referenceData;
    }

    public FlightOpsDashboardView compute(List<FlightLeg> allFlights, AirportTenant airport,
                                           FlightOpsQuery query, Instant now) {
        ZoneId zone = zoneOf(airport);
        Instant rangeStart = query.rangeStart() != null ? query.rangeStart() : startOfDay(now, zone);
        Instant rangeEnd = query.rangeEnd() != null ? query.rangeEnd() : startOfDay(now, zone).plusSeconds(86_400);
        boolean provisional = rangeEnd.isAfter(now);

        List<FlightLeg> filtered = allFlights.stream()
                .filter(f -> matchesDirection(f, airport, query.direction()))
                .filter(f -> matchesAirline(f, query.airline()))
                .filter(f -> matchesTerminal(f, query.terminal()))
                .filter(f -> matchesCity(f, query.city()))
                .filter(f -> matchesStatus(f, query.status()))
                .toList();

        List<FlightLeg> arrivalCohort = filtered.stream()
                .filter(f -> isArrival(f, airport))
                .filter(f -> inRange(f.getScheduledOnBlock(), rangeStart, rangeEnd))
                .toList();
        List<FlightLeg> departureCohort = filtered.stream()
                .filter(f -> isDeparture(f, airport))
                .filter(f -> inRange(f.getScheduledOffBlock(), rangeStart, rangeEnd))
                .toList();

        OtpResult arrivalOtp = computeOtp(arrivalCohort, true, provisional);
        OtpResult departureOtp = computeOtp(departureCohort, false, provisional);

        long delayIndicationCount = concat(arrivalCohort, departureCohort).stream()
                .filter(f -> !f.isCancelled() && !f.isDiverted())
                .filter(f -> {
                    Long delay = currentDelayMinutes(f, isArrival(f, airport));
                    return delay != null && delay >= ON_TIME_THRESHOLD_MINUTES;
                })
                .count();
        long cancelledOrDivertedCount = concat(arrivalCohort, departureCohort).stream()
                .filter(f -> f.isCancelled() || f.isDiverted())
                .count();

        KpiSummary kpis = new KpiSummary(
                arrivalCohort.size(), departureCohort.size(), arrivalOtp, departureOtp,
                delayIndicationCount, cancelledOrDivertedCount);

        List<HourlyTrafficPoint> hourlyTraffic = computeHourlyTraffic(arrivalCohort, departureCohort, zone);
        DelayDistribution actualDistribution = computeDelayDistribution(arrivalCohort, departureCohort, airport, true);
        DelayDistribution expectedDistribution = computeDelayDistribution(arrivalCohort, departureCohort, airport, false);
        List<OtpTrendPoint> otpTrend = computeOtpTrend(filtered, airport, rangeStart, rangeEnd, zone, now);
        List<RouteInsightEntry> topOrigins = topRoutes(arrivalCohort, FlightLeg::getOrigin);
        List<RouteInsightEntry> topDestinations = topRoutes(departureCohort, FlightLeg::getDestination);
        List<ExceptionEntry> exceptions = computeExceptions(filtered, airport, now);

        List<String> sourceSystems = filtered.stream().map(FlightLeg::getSourceSystem).distinct().sorted().toList();

        AirportSummary airportSummary = new AirportSummary(
                airport.getIcaoCode(), airport.getIataCode(), airport.getName(), airport.getTimezone());

        return new FlightOpsDashboardView(airportSummary, now, rangeStart, rangeEnd, sourceSystems, kpis,
                hourlyTraffic, actualDistribution, expectedDistribution, otpTrend, topOrigins, topDestinations,
                exceptions);
    }

    // --- Direction / cohort membership -------------------------------------------------

    static boolean isArrival(FlightLeg flight, AirportTenant airport) {
        return matchesIcao(flight.getDestination(), airport.getIcaoCode());
    }

    static boolean isDeparture(FlightLeg flight, AirportTenant airport) {
        return matchesIcao(flight.getOrigin(), airport.getIcaoCode());
    }

    private static boolean matchesIcao(String flightCode, String airportCode) {
        return flightCode != null && airportCode != null && flightCode.equalsIgnoreCase(airportCode);
    }

    static boolean inRange(Instant value, Instant rangeStart, Instant rangeEnd) {
        return value != null && !value.isBefore(rangeStart) && value.isBefore(rangeEnd);
    }

    // --- Filters -------------------------------------------------------------------------

    private boolean matchesDirection(FlightLeg flight, AirportTenant airport, FlightOpsQuery.Direction direction) {
        boolean arrival = isArrival(flight, airport);
        boolean departure = isDeparture(flight, airport);
        return switch (direction) {
            case ARRIVAL -> arrival;
            case DEPARTURE -> departure;
            case ALL -> arrival || departure;
        };
    }

    private boolean matchesAirline(FlightLeg flight, String airline) {
        if (airline == null || airline.isBlank()) return true;
        String label = flight.getAirlineName() != null ? flight.getAirlineName() : flight.getCarrier();
        return airline.equalsIgnoreCase(label) || airline.equalsIgnoreCase(flight.getCarrier());
    }

    private boolean matchesTerminal(FlightLeg flight, String terminal) {
        if (terminal == null || terminal.isBlank()) return true;
        return terminal.equalsIgnoreCase(flight.getOriginTerminal()) || terminal.equalsIgnoreCase(flight.getDestinationTerminal());
    }

    private boolean matchesCity(FlightLeg flight, String city) {
        if (city == null || city.isBlank()) return true;
        String originCity = referenceData.lookup(flight.getOrigin()).city();
        String destinationCity = referenceData.lookup(flight.getDestination()).city();
        return city.equalsIgnoreCase(originCity) || city.equalsIgnoreCase(destinationCity);
    }

    private boolean matchesStatus(FlightLeg flight, FlightOpsQuery.StatusFilter status) {
        return switch (status) {
            case ALL -> true;
            case CANCELLED -> flight.isCancelled();
            case DIVERTED -> flight.isDiverted();
        };
    }

    // --- OTP -------------------------------------------------------------------------------

    static OtpResult computeOtp(List<FlightLeg> cohort, boolean arrival, boolean provisional) {
        List<FlightLeg> eligibleForCohort = cohort.stream().filter(f -> !f.isCancelled() && !f.isDiverted()).toList();
        long cohortSize = eligibleForCohort.size();
        List<FlightLeg> withActualTimes = eligibleForCohort.stream()
                .filter(f -> hasBothActualTimes(f, arrival)).toList();
        long eligibleCount = withActualTimes.size();
        long onTimeCount = withActualTimes.stream()
                .filter(f -> isOnTime(actualDelayMinutes(f, arrival)))
                .count();

        Double onTimePercent = eligibleCount == 0 ? null : (onTimeCount * 100.0 / eligibleCount);
        Double coverage = cohortSize == 0 ? null : (eligibleCount * 100.0 / cohortSize);
        return new OtpResult(onTimePercent, onTimeCount, eligibleCount, cohortSize, coverage, provisional);
    }

    static boolean isOnTime(Long delayMinutes) {
        return delayMinutes != null && delayMinutes < ON_TIME_THRESHOLD_MINUTES;
    }

    private static boolean hasBothActualTimes(FlightLeg flight, boolean arrival) {
        return arrival
                ? flight.getScheduledOnBlock() != null && flight.getActualOnBlock() != null
                : flight.getScheduledOffBlock() != null && flight.getActualOffBlock() != null;
    }

    static Long actualDelayMinutes(FlightLeg flight, boolean arrival) {
        return arrival
                ? signedDelayMinutes(flight.getScheduledOnBlock(), flight.getActualOnBlock())
                : signedDelayMinutes(flight.getScheduledOffBlock(), flight.getActualOffBlock());
    }

    static Long expectedDelayMinutes(FlightLeg flight, boolean arrival) {
        return arrival
                ? signedDelayMinutes(flight.getScheduledOnBlock(), flight.getEstimatedOnBlock())
                : signedDelayMinutes(flight.getScheduledOffBlock(), flight.getEstimatedOffBlock());
    }

    /** Null if either input is null — never substitutes a different milestone (e.g.
     * landing for IN, takeoff for OUT); callers always pass the matching block-time pair. */
    static Long signedDelayMinutes(Instant scheduled, Instant observed) {
        if (scheduled == null || observed == null) return null;
        return Duration.between(scheduled, observed).toMinutes();
    }

    private static Long currentDelayMinutes(FlightLeg flight, boolean arrival) {
        Long actual = actualDelayMinutes(flight, arrival);
        return actual != null ? actual : expectedDelayMinutes(flight, arrival);
    }

    // --- Delay distribution ---------------------------------------------------------------

    enum DelayBucket { EARLY_OR_ON_SCHEDULE, ONE_TO_14, FIFTEEN_TO_29, THIRTY_TO_59, SIXTY_PLUS }

    static DelayBucket bucketOf(long minutes) {
        if (minutes <= 0) return DelayBucket.EARLY_OR_ON_SCHEDULE;
        if (minutes < 15) return DelayBucket.ONE_TO_14;
        if (minutes < 30) return DelayBucket.FIFTEEN_TO_29;
        if (minutes < 60) return DelayBucket.THIRTY_TO_59;
        return DelayBucket.SIXTY_PLUS;
    }

    private DelayDistribution computeDelayDistribution(List<FlightLeg> arrivalCohort, List<FlightLeg> departureCohort,
                                                         AirportTenant airport, boolean actual) {
        long early = 0, oneTo14 = 0, fifteenTo29 = 0, thirtyTo59 = 0, sixtyPlus = 0, missing = 0;
        for (FlightLeg flight : concat(arrivalCohort, departureCohort)) {
            if (flight.isCancelled() || flight.isDiverted()) continue;
            boolean arrival = isArrival(flight, airport);
            Long delay = actual ? actualDelayMinutes(flight, arrival) : expectedDelayMinutes(flight, arrival);
            if (delay == null) {
                missing++;
                continue;
            }
            switch (bucketOf(delay)) {
                case EARLY_OR_ON_SCHEDULE -> early++;
                case ONE_TO_14 -> oneTo14++;
                case FIFTEEN_TO_29 -> fifteenTo29++;
                case THIRTY_TO_59 -> thirtyTo59++;
                case SIXTY_PLUS -> sixtyPlus++;
            }
        }
        return new DelayDistribution(early, oneTo14, fifteenTo29, thirtyTo59, sixtyPlus, missing);
    }

    // --- Hourly traffic ---------------------------------------------------------------------

    private List<HourlyTrafficPoint> computeHourlyTraffic(List<FlightLeg> arrivalCohort,
                                                            List<FlightLeg> departureCohort, ZoneId zone) {
        long[] scheduledArr = new long[24];
        long[] scheduledDep = new long[24];
        long[] actualArr = new long[24];
        long[] actualDep = new long[24];

        for (FlightLeg flight : arrivalCohort) {
            scheduledArr[hourOf(flight.getScheduledOnBlock(), zone)]++;
            if (flight.getActualOnBlock() != null) {
                actualArr[hourOf(flight.getActualOnBlock(), zone)]++;
            }
        }
        for (FlightLeg flight : departureCohort) {
            scheduledDep[hourOf(flight.getScheduledOffBlock(), zone)]++;
            if (flight.getActualOffBlock() != null) {
                actualDep[hourOf(flight.getActualOffBlock(), zone)]++;
            }
        }

        List<HourlyTrafficPoint> points = new ArrayList<>(24);
        for (int hour = 0; hour < 24; hour++) {
            points.add(new HourlyTrafficPoint(hour, scheduledArr[hour], scheduledDep[hour], actualArr[hour], actualDep[hour]));
        }
        return points;
    }

    private static int hourOf(Instant instant, ZoneId zone) {
        return instant.atZone(zone).getHour();
    }

    // --- OTP trend ---------------------------------------------------------------------------

    private List<OtpTrendPoint> computeOtpTrend(List<FlightLeg> filtered, AirportTenant airport,
                                                 Instant rangeStart, Instant rangeEnd, ZoneId zone, Instant now) {
        Duration span = Duration.between(rangeStart, rangeEnd);
        boolean hourly = span.toHours() <= 48;
        Duration bucketSize = hourly ? Duration.ofHours(1) : Duration.ofDays(1);

        List<OtpTrendPoint> points = new ArrayList<>();
        Instant cursor = rangeStart;
        while (cursor.isBefore(rangeEnd)) {
            final Instant currentBucketStart = cursor;
            final Instant currentBucketEnd = cursor.plus(bucketSize);
            boolean bucketProvisional = currentBucketEnd.isAfter(now);

            List<FlightLeg> arrBucket = filtered.stream()
                    .filter(f -> isArrival(f, airport))
                    .filter(f -> inRange(f.getScheduledOnBlock(), currentBucketStart, currentBucketEnd))
                    .toList();
            List<FlightLeg> depBucket = filtered.stream()
                    .filter(f -> isDeparture(f, airport))
                    .filter(f -> inRange(f.getScheduledOffBlock(), currentBucketStart, currentBucketEnd))
                    .toList();

            String label = hourly
                    ? String.valueOf(currentBucketStart.atZone(zone).getHour())
                    : currentBucketStart.atZone(zone).toLocalDate().toString();

            points.add(new OtpTrendPoint(currentBucketStart, label,
                    computeOtp(arrBucket, true, bucketProvisional),
                    computeOtp(depBucket, false, bucketProvisional)));
            cursor = currentBucketEnd;
        }
        return points;
    }

    // --- Route / city insights -----------------------------------------------------------

    private List<RouteInsightEntry> topRoutes(List<FlightLeg> cohort, java.util.function.Function<FlightLeg, String> codeExtractor) {
        Map<String, Long> counts = cohort.stream()
                .map(codeExtractor)
                .filter(code -> code != null && !code.isBlank())
                .collect(Collectors.groupingBy(c -> c, Collectors.counting()));

        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(MAX_ROUTE_INSIGHTS)
                .map(entry -> {
                    AirportInfo info = referenceData.lookup(entry.getKey());
                    return new RouteInsightEntry(info.icaoCode(), info.iataCode(), info.name(), info.city(),
                            info.country(), entry.getValue());
                })
                .toList();
    }

    // --- Exceptions --------------------------------------------------------------------------

    private List<ExceptionEntry> computeExceptions(List<FlightLeg> filtered, AirportTenant airport, Instant now) {
        List<ExceptionEntry> entries = new ArrayList<>();
        for (FlightLeg flight : filtered) {
            boolean arrival = isArrival(flight, airport);
            boolean stale = flight.getUpdatedAt() != null
                    && Duration.between(flight.getUpdatedAt(), now).toMillis() > STALE_THRESHOLD_MS;

            if (flight.isCancelled() || flight.isDiverted()) {
                entries.add(new ExceptionEntry(flight.getId().toString(), flight.getCarrier(), flight.getFlightNumber(),
                        flight.getOrigin(), flight.getDestination(), flight.isCancelled() ? "CANCELLED" : "DIVERTED",
                        null, null, flight.getSourceSystem(), stale, null));
                continue;
            }

            Long actualDelay = actualDelayMinutes(flight, arrival);
            Long expectedDelay = expectedDelayMinutes(flight, arrival);
            Long current = actualDelay != null ? actualDelay : expectedDelay;

            if (current != null && current >= ON_TIME_THRESHOLD_MINUTES) {
                String severity = current >= 60 ? "CRITICAL" : "WARNING";
                entries.add(new ExceptionEntry(flight.getId().toString(), flight.getCarrier(), flight.getFlightNumber(),
                        flight.getOrigin(), flight.getDestination(), severity, actualDelay, expectedDelay,
                        flight.getSourceSystem(), stale, null));
            } else if (stale) {
                entries.add(new ExceptionEntry(flight.getId().toString(), flight.getCarrier(), flight.getFlightNumber(),
                        flight.getOrigin(), flight.getDestination(), "STALE", actualDelay, expectedDelay,
                        flight.getSourceSystem(), true, "No update from " + flight.getSourceSystem() + " in over 5 minutes."));
            } else if (missingTimeIsOverdue(flight, arrival, now)) {
                String reason = arrival
                        ? "Scheduled on-block time has passed with no actual or estimated on-block time recorded yet."
                        : "Scheduled off-block time has passed with no actual or estimated off-block time recorded yet.";
                entries.add(new ExceptionEntry(flight.getId().toString(), flight.getCarrier(), flight.getFlightNumber(),
                        flight.getOrigin(), flight.getDestination(), "MISSING_TIME", null, null,
                        flight.getSourceSystem(), stale, reason));
            }
        }

        return entries.stream()
                .sorted(Comparator.comparing(FlightOpsMetricsService::severityRank)
                        .thenComparing(e -> Math.abs(magnitudeOf(e)), Comparator.reverseOrder()))
                .limit(MAX_EXCEPTIONS)
                .toList();
    }

    private static boolean missingTimeIsOverdue(FlightLeg flight, boolean arrival, Instant now) {
        Instant scheduled = arrival ? flight.getScheduledOnBlock() : flight.getScheduledOffBlock();
        Instant actual = arrival ? flight.getActualOnBlock() : flight.getActualOffBlock();
        Instant estimated = arrival ? flight.getEstimatedOnBlock() : flight.getEstimatedOffBlock();
        return scheduled != null && scheduled.isBefore(now) && actual == null && estimated == null;
    }

    private static int severityRank(ExceptionEntry e) {
        return switch (e.severity()) {
            case "CRITICAL" -> 0;
            case "CANCELLED", "DIVERTED" -> 1;
            case "WARNING" -> 2;
            case "STALE" -> 3;
            default -> 4;
        };
    }

    private static long magnitudeOf(ExceptionEntry e) {
        if (e.actualDelayMinutes() != null) return e.actualDelayMinutes();
        if (e.expectedDelayMinutes() != null) return e.expectedDelayMinutes();
        return 0;
    }

    // --- Helpers ---------------------------------------------------------------------------

    private static ZoneId zoneOf(AirportTenant airport) {
        try {
            return ZoneId.of(airport.getTimezone());
        } catch (Exception e) {
            return ZoneId.of("UTC");
        }
    }

    static Instant startOfDay(Instant now, ZoneId zone) {
        ZonedDateTime zoned = now.atZone(zone);
        return zoned.toLocalDate().atStartOfDay(zone).toInstant();
    }

    @SafeVarargs
    private static List<FlightLeg> concat(List<FlightLeg>... lists) {
        List<FlightLeg> result = new ArrayList<>();
        for (List<FlightLeg> list : lists) result.addAll(list);
        return result;
    }
}
