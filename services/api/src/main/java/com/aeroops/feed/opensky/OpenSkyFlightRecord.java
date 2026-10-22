package com.aeroops.feed.opensky;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Mirrors one element of OpenSky Network's {@code /api/flights/arrival} and
 * {@code /api/flights/departure} JSON array response. {@code firstSeen}/{@code lastSeen}
 * are Unix epoch seconds (not millis) per OpenSky's documented response shape — converted
 * explicitly to {@link java.time.Instant} in {@link OpenSkyFlightMapper}, not via a Jackson
 * date module, to keep that conversion visible and testable in one place.
 *
 * <p>{@code @JsonIgnoreProperties(ignoreUnknown = true)}: OpenSky's response includes several
 * fields this adapter has no use for (icao24, departureAirportCandidatesCount, etc.) — ignored
 * rather than mapped, so an undocumented additional field in a future response never breaks
 * deserialization.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenSkyFlightRecord(
        @JsonProperty("callsign") String callsign,
        @JsonProperty("estDepartureAirport") String estDepartureAirport,
        @JsonProperty("estArrivalAirport") String estArrivalAirport,
        @JsonProperty("firstSeen") Long firstSeen,
        @JsonProperty("lastSeen") Long lastSeen
) {
}
