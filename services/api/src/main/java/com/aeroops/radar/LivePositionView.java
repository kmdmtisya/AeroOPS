package com.aeroops.radar;

import java.time.Instant;

/** API projection of one aircraft's live position, mapped from {@link Flightradar24PositionRecord}. */
public record LivePositionView(
        String id,
        String callsign,
        String flightNumber,
        String registration,
        String aircraftType,
        String airlineIcao,
        double lat,
        double lon,
        Integer headingDegrees,
        Integer altitudeFt,
        Integer groundSpeedKt,
        Integer verticalSpeedFpm,
        String originIcao,
        String destinationIcao,
        Instant lastUpdatedAt,
        Instant eta,
        String source
) {
}
