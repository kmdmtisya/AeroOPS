package com.aeroops.feed.flightradar24;

import com.aeroops.feed.ProviderFlightRecord;
import com.aeroops.radar.Flightradar24PositionRecord;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure mapping logic — no Spring, no network — turning one real Flightradar24 live-
 * position record into this app's provider-agnostic {@link ProviderFlightRecord}, or
 * {@link Optional#empty()} when it can't be mapped honestly. Mirrors
 * {@code OpenSkyFlightMapper}'s structure and its "never invent a field the provider
 * didn't report" rule.
 *
 * <p><strong>What this does NOT do</strong> (see docs/AEROOPS_EXECUTION_PLAN_PHASE9.md):
 * never sets a terminal/gate — this endpoint has no such field, unlike FlightAware's
 * hypothesized one; never sets a scheduled time — this endpoint only ever reports actual
 * live telemetry plus one {@code eta}. That {@code eta} is mapped to {@code estimatedOn}
 * (estimated landing) rather than {@code estimatedIn} (estimated on-block) as a best-
 * effort approximation — Flightradar24 is an ADS-B/telemetry tracker, not an airline ops
 * system, so "eta" most plausibly means estimated touchdown, not gate arrival, but this is
 * not verified against real documentation (not confirmable at all under the Sandbox tier,
 * which returns no scheduled/actual block times to cross-check against either).
 */
public final class Flightradar24FlightMapper {

    /** Flightradar24's own "flight" field (e.g. "SK7679") is already carrier+number, not a
     * raw ADS-B callsign — same 2-3 letter + digits shape OpenSky's callsigns have, reused
     * here as a fallback against the callsign when "flight" itself is missing. */
    private static final Pattern FLIGHT_CODE_PATTERN = Pattern.compile("^([A-Za-z]{2,3})(\\d+[A-Za-z]*)$");

    private Flightradar24FlightMapper() {
    }

    public static Optional<ProviderFlightRecord> map(Flightradar24PositionRecord record) {
        String identifier = firstNonBlank(record.flight(), record.callsign());
        if (identifier == null || record.origIcao() == null || record.origIcao().isBlank()
                || record.destIcao() == null || record.destIcao().isBlank()) {
            return Optional.empty();
        }

        String carrier;
        String flightNumber;
        Matcher matcher = FLIGHT_CODE_PATTERN.matcher(identifier.trim());
        if (matcher.matches()) {
            carrier = matcher.group(1).toUpperCase();
            flightNumber = matcher.group(2);
        } else {
            carrier = identifier;
            flightNumber = identifier;
        }

        String airlineIcao = firstNonBlank(record.operatingAs(), record.paintedAs());
        Instant estimatedOn = parseInstant(record.eta());
        Instant sourceTimestamp = parseInstant(record.timestamp());

        ProviderFlightRecord providerRecord = new ProviderFlightRecord(
                "FLIGHTRADAR24",                 // provider
                "FR24-" + record.fr24Id(),       // providerFlightId
                null,                            // airlineName — not provided by this endpoint
                null,                            // airlineIata — not provided
                airlineIcao,                     // airlineIcao
                flightNumber,                    // flightNumber
                record.callsign(),               // callsign
                List.of(),                       // codeshares — not provided
                record.origIcao(),                // origin
                record.destIcao(),                // destination
                record.reg(),                     // aircraftRegistration
                record.type(),                    // aircraftType
                null, null, null, null,           // originTerminal/destinationTerminal/originGate/destinationGate — not provided
                null, null, null,                 // OUT: scheduledOut, estimatedOut, actualOut
                null, null, null,                 // OFF: scheduledOff, estimatedOff, actualOff
                null, estimatedOn, null,          // ON: scheduledOn, estimatedOn (= eta, see class javadoc), actualOn
                null, null, null,                 // IN: scheduledIn, estimatedIn, actualIn
                record.source(),                  // status
                false,                            // cancelled — not reported by this endpoint, never guessed
                false,                            // diverted — not reported by this endpoint, never guessed
                sourceTimestamp
        );
        return Optional.of(providerRecord);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
