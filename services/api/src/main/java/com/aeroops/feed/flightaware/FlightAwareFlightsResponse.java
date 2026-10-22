package com.aeroops.feed.flightaware;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Best-effort hypothesis for the envelope wrapping an airport-flights response — a flat
 * array plus a next-page link, following the common "links.next" pagination shape used by
 * several REST APIs. <strong>Unverified against FlightAware's actual (login-gated) API
 * reference</strong> — see {@link FlightAwareFeedProperties}'s javadoc. If the real
 * response is a bare array instead, {@link FlightAwareClientImpl} falls back to treating
 * the whole body as the flights list with no next page, so this hypothesis being wrong
 * degrades gracefully rather than breaking entirely.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FlightAwareFlightsResponse(
        @JsonProperty("arrivals") List<FlightAwareFlightRecord> arrivals,
        @JsonProperty("departures") List<FlightAwareFlightRecord> departures,
        @JsonProperty("links") Links links,
        @JsonProperty("num_pages") Integer numPages
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Links(@JsonProperty("next") String next) {
    }
}
