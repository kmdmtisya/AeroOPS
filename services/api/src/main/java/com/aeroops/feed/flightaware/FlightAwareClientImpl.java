package com.aeroops.feed.flightaware;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Calls FlightAware AeroAPI's airport-flights-style endpoint for a window of {@code
 * importWindowHours} hours either side of "now." <strong>The exact endpoint path and
 * response shape below are a best-effort hypothesis, NOT verified against FlightAware's
 * actual (login-gated) API reference</strong> — see {@link FlightAwareFeedProperties}'s
 * javadoc. Authentication (the one detail actually confirmed from FlightAware's public
 * page) uses an {@code x-apikey} header, base URL {@code https://aeroapi.flightaware.com/
 * aeroapi/}.
 *
 * <p>Resilience, per the request's own §8 requirements: bounded 3-attempt retry with
 * exponential backoff on transient failures; explicit {@code Retry-After} handling on
 * {@code 429}; a safety-bounded pagination loop (max {@link #MAX_PAGES} pages) following a
 * {@code links.next} cursor if present, falling back to "no more pages" if the response
 * isn't shaped the way {@link FlightAwareFlightsResponse} hypothesizes; a 5-second connect/
 * read timeout. Any non-2xx or exhausted-retry failure is logged and treated as an empty
 * result, never thrown — the same "one bad tick never crashes anything" convention {@code
 * OpenSkyFlightClientImpl} uses, more important here since this adapter also costs real
 * money per call.
 */
@Component
public class FlightAwareClientImpl implements FlightAwareClient {

    private static final Logger log = LoggerFactory.getLogger(FlightAwareClientImpl.class);
    private static final String BASE_URL = "https://aeroapi.flightaware.com/aeroapi";
    private static final int MAX_PAGES = 10;
    private static final int MAX_ATTEMPTS = 3;

    private final RestClient restClient;
    private final FlightAwareFeedProperties properties;

    public FlightAwareClientImpl(FlightAwareFeedProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5_000);
        requestFactory.setReadTimeout(5_000);
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public List<FlightAwareFlightRecord> fetchAirportFlights(String airportIcao, int importWindowHours) {
        Instant now = Instant.now();
        Instant start = now.minus(importWindowHours, ChronoUnit.HOURS);
        Instant end = now.plus(importWindowHours, ChronoUnit.HOURS);

        List<FlightAwareFlightRecord> all = new ArrayList<>();
        // Hypothesized path: /airports/{id}/flights. Unverified — see class javadoc.
        String uri = BASE_URL + "/airports/" + airportIcao + "/flights?start=" + start + "&end=" + end;

        for (int page = 0; page < MAX_PAGES && uri != null; page++) {
            FlightAwareFlightsResponse response = fetchWithRetry(uri);
            if (response == null) break;

            if (response.arrivals() != null) all.addAll(response.arrivals());
            if (response.departures() != null) all.addAll(response.departures());

            String next = response.links() != null ? response.links().next() : null;
            uri = (next != null && !next.isBlank()) ? (next.startsWith("http") ? next : BASE_URL + next) : null;
        }

        return all;
    }

    private FlightAwareFlightsResponse fetchWithRetry(String uri) {
        long backoffMs = 500;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return restClient.get()
                        .uri(uri)
                        .header("x-apikey", properties.getApiKey())
                        .retrieve()
                        .body(FlightAwareFlightsResponse.class);
            } catch (RestClientResponseException e) {
                if (e.getStatusCode() == HttpStatusCode.valueOf(404)) {
                    log.info("FlightAware airport-flights for {}: no flights found", uri);
                    return null;
                }
                if (e.getStatusCode() == HttpStatusCode.valueOf(429)) {
                    long retryAfterMs = retryAfterMillis(e, backoffMs);
                    log.warn("FlightAware rate-limited (429) on attempt {}/{}, waiting {}ms before retry",
                            attempt, MAX_ATTEMPTS, retryAfterMs);
                    sleep(retryAfterMs);
                    backoffMs *= 2;
                    continue;
                }
                log.warn("FlightAware request failed: HTTP {} — {}", e.getStatusCode().value(), e.getMessage());
                return null;
            } catch (Exception e) {
                if (attempt == MAX_ATTEMPTS) {
                    log.warn("FlightAware request failed after {} attempts: {}", MAX_ATTEMPTS, e.getMessage());
                    return null;
                }
                log.warn("FlightAware request failed (attempt {}/{}): {} — retrying in {}ms",
                        attempt, MAX_ATTEMPTS, e.getMessage(), backoffMs);
                sleep(backoffMs);
                backoffMs *= 2;
            }
        }
        return null;
    }

    private long retryAfterMillis(RestClientResponseException e, long fallbackMs) {
        String header = e.getResponseHeaders() != null ? e.getResponseHeaders().getFirst("Retry-After") : null;
        if (header != null) {
            try {
                return Long.parseLong(header.trim()) * 1000L;
            } catch (NumberFormatException ignored) {
                // Retry-After may be an HTTP-date instead of delta-seconds — unhandled here,
                // fall back to the exponential backoff value rather than failing the call.
            }
        }
        return fallbackMs;
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
