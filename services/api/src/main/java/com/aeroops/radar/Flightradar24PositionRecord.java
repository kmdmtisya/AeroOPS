package com.aeroops.radar;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One entry of {@code GET /api/live/flight-positions/full}'s {@code data} array. Field
 * names are confirmed against a real response (see {@link Flightradar24Properties}'s
 * javadoc) — this is not a guessed shape.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Flightradar24PositionRecord(
        @JsonProperty("fr24_id") String fr24Id,
        String flight,
        String callsign,
        Double lat,
        Double lon,
        Integer track,
        Integer alt,
        Integer gspeed,
        Integer vspeed,
        String squawk,
        String timestamp,
        String source,
        String hex,
        String type,
        String reg,
        @JsonProperty("painted_as") String paintedAs,
        @JsonProperty("operating_as") String operatingAs,
        @JsonProperty("orig_iata") String origIata,
        @JsonProperty("orig_icao") String origIcao,
        @JsonProperty("dest_iata") String destIata,
        @JsonProperty("dest_icao") String destIcao,
        String eta
) {
}
