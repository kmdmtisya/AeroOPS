package com.aeroops.radar;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * Pure, stateless mapping from the raw Flightradar24 JSON shape to this app's own view —
 * same convention as OpenSkyFlightMapper/FlightAwareFlightMapper.
 */
public final class Flightradar24PositionMapper {

    private Flightradar24PositionMapper() {
    }

    /** Skipped only when lat/lon is missing — nothing else here is essential to plotting
     * a marker, and every other field already tolerates "unknown" via a null/dash on the
     * frontend, matching this project's honest-empty-state convention. */
    public static Optional<LivePositionView> map(Flightradar24PositionRecord record) {
        if (record.lat() == null || record.lon() == null) {
            return Optional.empty();
        }
        String airline = record.operatingAs() != null ? record.operatingAs() : record.paintedAs();
        return Optional.of(new LivePositionView(
                record.fr24Id(),
                record.callsign(),
                record.flight(),
                record.reg(),
                record.type(),
                airline,
                record.lat(),
                record.lon(),
                record.track(),
                record.alt(),
                record.gspeed(),
                record.vspeed(),
                record.origIcao(),
                record.destIcao(),
                parseInstant(record.timestamp()),
                parseInstant(record.eta()),
                record.source()
        ));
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
