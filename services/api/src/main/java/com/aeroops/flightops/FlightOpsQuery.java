package com.aeroops.flightops;

import java.time.Instant;

/**
 * Filter/range parameters for {@code GET /v1/dashboard/flight-ops} — never a DB entity.
 * {@code rangeStart}/{@code rangeEnd} are nullable: {@link FlightOpsMetricsService} fills
 * in "today, in the airport's own timezone" when omitted, computed from the tenant's own
 * {@code AirportTenant.timezone} rather than a hardcoded Dubai assumption, so the same
 * endpoint stays correct if a future tenant represents a different airport.
 */
public record FlightOpsQuery(
        Direction direction,
        Instant rangeStart,
        Instant rangeEnd,
        String airline,
        String terminal,
        String city,
        StatusFilter status
) {

    public enum Direction { ARRIVAL, DEPARTURE, ALL }

    public enum StatusFilter { ALL, CANCELLED, DIVERTED }

    public static FlightOpsQuery defaults() {
        return new FlightOpsQuery(Direction.ALL, null, null, null, null, null, StatusFilter.ALL);
    }
}
