package com.aeroops.feed.flightaware;

import com.aeroops.feed.ProviderFlightRecord;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

/**
 * Pure mapping logic — no Spring, no network, no DB — turning one best-effort-shaped
 * {@link FlightAwareFlightRecord} into the provider-agnostic {@link ProviderFlightRecord},
 * mirroring the role {@code com.aeroops.feed.opensky.OpenSkyFlightMapper} plays for OpenSky.
 * See {@link FlightAwareFeedProperties}'s javadoc for the standing "field names are an
 * unverified hypothesis" caveat that governs every decision in this class.
 *
 * <p>Skips a record only when it genuinely cannot be identified at all (no flight
 * identifier and no origin/destination) — unlike OpenSky's mapper, this does not reject
 * records missing airline/aircraft/gate data, since the whole point of this adapter is to
 * surface whichever of those fields a real response does carry; partial data is still
 * useful here; see {@link ProviderFlightRecord}'s javadoc on why every such field is
 * nullable all the way through.
 */
public final class FlightAwareFlightMapper {

    private FlightAwareFlightMapper() {
    }

    public static Optional<ProviderFlightRecord> map(FlightAwareFlightRecord record) {
        String providerFlightId = firstNonBlank(record.faFlightId(), record.ident(), record.identIcao());
        String origin = airportCode(record.origin());
        String destination = airportCode(record.destination());

        if (providerFlightId.isEmpty() || origin == null || destination == null) {
            return Optional.empty();
        }

        ProviderFlightRecord mapped = new ProviderFlightRecord(
                "FLIGHTAWARE",
                providerFlightId,
                null, // airline name: not present in this hypothesis's fields — AeroAPI's
                      // real response may carry it under a different key; left null (not
                      // guessed) until verified.
                record.operatorIata(),
                record.operatorIcao(),
                firstNonBlank(record.flightNumber(), record.identIata(), record.ident()),
                record.ident(),
                record.codeshares() != null ? record.codeshares() : List.of(),
                origin,
                destination,
                record.registration(),
                record.aircraftType(),
                record.terminalOrigin(),
                record.terminalDestination(),
                record.gateOrigin(),
                record.gateDestination(),
                parseInstant(record.scheduledOut()),
                parseInstant(record.estimatedOut()),
                parseInstant(record.actualOut()),
                parseInstant(record.scheduledOff()),
                parseInstant(record.estimatedOff()),
                parseInstant(record.actualOff()),
                parseInstant(record.scheduledOn()),
                parseInstant(record.estimatedOn()),
                parseInstant(record.actualOn()),
                parseInstant(record.scheduledIn()),
                parseInstant(record.estimatedIn()),
                parseInstant(record.actualIn()),
                record.status(),
                Boolean.TRUE.equals(record.cancelled()),
                Boolean.TRUE.equals(record.diverted()),
                Instant.now()
        );

        return Optional.of(mapped);
    }

    /** Reads an airport ICAO/IATA code out of either a plain JSON string or a nested
     * object shape (see FlightAwareFlightRecord's javadoc on why this is a JsonNode, not
     * a fixed type) — tries the string case first, then common nested-field names. */
    private static String airportCode(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (node.isTextual()) {
            String text = node.asText();
            return text.isBlank() ? null : text;
        }
        for (String field : List.of("code_icao", "code", "code_iata")) {
            JsonNode value = node.get(field);
            if (value != null && value.isTextual() && !value.asText().isBlank()) {
                return value.asText();
            }
        }
        return null;
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            // Unverified timestamp format — AeroAPI may not use plain ISO-8601 instants.
            // Treated as "not provided" rather than throwing, consistent with this
            // adapter's whole best-effort posture; logging is the scheduler's job, not
            // this pure function's.
            return null;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }
}
