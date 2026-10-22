package com.aeroops.feed.opensky;

import com.aeroops.flights.FlightEventPayload;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure mapping logic — no Spring, no network, no DB — turning one real OpenSky flight record
 * into this system's canonical {@link FlightEventPayload}, or {@link Optional#empty()} when it
 * can't be mapped honestly. Kept separate from {@link OpenSkyFeedScheduler} so this logic is
 * unit-testable without mocking HTTP, the same role {@code RiskScorer} plays for risk rules.
 *
 * <p><strong>What this does NOT do</strong> (see docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7
 * for the full list of caveats): never sets scheduled/estimated times — OpenSky's flights
 * endpoints don't have them, there is nothing to map; never invents an origin/destination
 * airport when OpenSky's own data has it as null; never fabricates a carrier/flight-number
 * split that isn't actually present in the callsign.
 */
public final class OpenSkyFlightMapper {

    /** ADS-B callsigns are typically 3-letter ICAO airline code + flight number, e.g.
     * "UAE202 " (OpenSky pads with trailing spaces) -> carrier "UAE", number "202". Falls
     * back to treating the whole trimmed callsign as the flight number (with an empty
     * carrier) when it doesn't match this shape, e.g. general-aviation tail numbers —
     * documented limitation, not a silently-dropped record. */
    private static final Pattern CALLSIGN_PATTERN = Pattern.compile("^([A-Za-z]{2,4})(\\d+[A-Za-z]*)$");

    public enum Direction {
        ARRIVAL,
        DEPARTURE
    }

    private OpenSkyFlightMapper() {
    }

    public static Optional<FlightEventPayload> map(OpenSkyFlightRecord record, Direction direction, String airportIcao) {
        String callsign = record.callsign() == null ? null : record.callsign().trim();
        if (callsign == null || callsign.isBlank()) {
            return Optional.empty();
        }

        String otherAirport = direction == Direction.ARRIVAL ? record.estDepartureAirport() : record.estArrivalAirport();
        // Confirmed live against real OpenSky data: estDepartureAirport/estArrivalAirport is
        // sometimes OpenSky's own best-effort GUESS (its name: "est..." = estimated, not
        // confirmed) and can equal the configured airport itself for an arrival/departure —
        // an international flight cannot both depart from and arrive at the same airport, so
        // treating that as the real origin/destination would be fabricating a route, not
        // reporting one. Skipped rather than guessed, per this mapper's own "never invent an
        // airport" rule.
        if (otherAirport == null || otherAirport.isBlank() || otherAirport.equalsIgnoreCase(airportIcao)) {
            return Optional.empty();
        }

        Long timestampEpochSeconds = direction == Direction.ARRIVAL ? record.lastSeen() : record.firstSeen();
        if (timestampEpochSeconds == null) {
            return Optional.empty();
        }
        Instant actualTime = Instant.ofEpochSecond(timestampEpochSeconds);

        // FlightEventPayload.validate() requires both carrier and flight_number to be
        // non-blank, so the no-match fallback can't leave either empty — using the whole
        // callsign for both keeps the record (rather than having it silently rejected by
        // IngestionService further downstream) while still not fabricating a split that
        // isn't actually present in the data.
        String carrier;
        String flightNumber;
        Matcher matcher = CALLSIGN_PATTERN.matcher(callsign);
        if (matcher.matches()) {
            carrier = matcher.group(1).toUpperCase();
            flightNumber = matcher.group(2);
        } else {
            carrier = callsign;
            flightNumber = callsign;
        }

        String origin = direction == Direction.ARRIVAL ? otherAirport : airportIcao;
        String destination = direction == Direction.ARRIVAL ? airportIcao : otherAirport;
        String lifecycle = direction == Direction.ARRIVAL ? "ON_BLOCK" : "OFF_BLOCK";
        LocalDate serviceDate = actualTime.atZone(ZoneOffset.UTC).toLocalDate();

        String externalId = "OPENSKY-" + callsign.replace(' ', '_') + "-" + direction + "-" + serviceDate;

        FlightEventPayload payload = new FlightEventPayload(
                externalId,
                carrier,
                flightNumber,
                serviceDate,
                origin,
                destination,
                null, null, direction == Direction.ARRIVAL ? actualTime : null,
                null, null, direction == Direction.DEPARTURE ? actualTime : null,
                lifecycle);

        return Optional.of(payload);
    }
}
