package com.aeroops.feed.opensky;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Calls OpenSky Network's real {@code /api/flights/arrival} and {@code /api/flights/departure}
 * endpoints for a trailing 24-hour window ending 24 hours ago — confirmed live (not just from
 * docs) that these endpoints 403 with "You cannot access historical flights" for anything
 * recent, and OpenSky's own documentation states this data is "updated by a batch process at
 * night," so querying anything inside the last ~24h returns nothing useful regardless. Always
 * requesting [now-48h, now-24h] keeps every call inside both the documented "≤2 days" window
 * size limit and the "previous day or earlier" availability rule.
 *
 * <p>A plain {@code 404} is OpenSky's documented response for "no flights found in this
 * window" — treated as a normal empty result, not an error. Any other failure (429 rate limit,
 * network error, 403, malformed response) is logged and treated as an empty result too, so one
 * bad tick never crashes the scheduler or the application — this is a best-effort convenience
 * feed, not a path anything else depends on.
 */
@Component
public class OpenSkyFlightClientImpl implements OpenSkyFlightClient {

    private static final Logger log = LoggerFactory.getLogger(OpenSkyFlightClientImpl.class);
    private static final String BASE_URL = "https://opensky-network.org/api";

    private final RestClient restClient;
    private final OpenSkyTokenClient tokenClient;
    private final OpenSkyFeedProperties properties;

    public OpenSkyFlightClientImpl(OpenSkyTokenClient tokenClient, OpenSkyFeedProperties properties) {
        this.restClient = RestClient.create();
        this.tokenClient = tokenClient;
        this.properties = properties;
    }

    @Override
    public List<OpenSkyFlightRecord> fetchArrivals(String airportIcao) {
        return fetch("/flights/arrival", airportIcao);
    }

    @Override
    public List<OpenSkyFlightRecord> fetchDepartures(String airportIcao) {
        return fetch("/flights/departure", airportIcao);
    }

    private List<OpenSkyFlightRecord> fetch(String path, String airportIcao) {
        Instant now = Instant.now();
        long end = now.minus(1, ChronoUnit.DAYS).getEpochSecond();
        long begin = now.minus(2, ChronoUnit.DAYS).getEpochSecond();

        try {
            String token = tokenClient.getAccessToken(properties);
            OpenSkyFlightRecord[] records = restClient.get()
                    .uri(BASE_URL + path + "?airport={airport}&begin={begin}&end={end}", airportIcao, begin, end)
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(OpenSkyFlightRecord[].class);
            return records == null ? List.of() : List.of(records);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode() == HttpStatusCode.valueOf(404)) {
                log.info("OpenSky {} for {}: no flights found in window [{}, {}]", path, airportIcao, begin, end);
            } else {
                log.warn("OpenSky {} for {} failed: HTTP {} — {}", path, airportIcao, e.getStatusCode().value(),
                        e.getMessage());
            }
            return List.of();
        } catch (Exception e) {
            log.warn("OpenSky {} for {} failed: {}", path, airportIcao, e.getMessage());
            return List.of();
        }
    }
}
