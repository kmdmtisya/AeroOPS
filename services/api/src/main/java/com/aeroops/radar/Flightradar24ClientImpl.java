package com.aeroops.radar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Calls Flightradar24 API's {@code /api/live/flight-positions/full} endpoint. Base URL,
 * auth header shape ({@code Authorization: Bearer <token>}, {@code Accept-Version: v1})
 * and the response field names are all confirmed against a real response — see {@link
 * Flightradar24Properties}'s javadoc for what is and isn't verified (the Sandbox-tier
 * token used during development returns fixed example data regardless of {@code bounds}).
 */
@Component
public class Flightradar24ClientImpl implements Flightradar24Client {

    private static final Logger log = LoggerFactory.getLogger(Flightradar24ClientImpl.class);
    private static final String BASE_URL = "https://fr24api.flightradar24.com/api";

    private final RestClient restClient;
    private final Flightradar24Properties properties;

    public Flightradar24ClientImpl(Flightradar24Properties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5_000);
        requestFactory.setReadTimeout(5_000);
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public List<Flightradar24PositionRecord> fetchLivePositions(String bounds) {
        try {
            Flightradar24LiveResponse response = restClient.get()
                    .uri(BASE_URL + "/live/flight-positions/full?bounds=" + bounds)
                    .header("Authorization", "Bearer " + properties.getApiToken())
                    .header("Accept-Version", "v1")
                    .header("Accept", "application/json")
                    .retrieve()
                    .body(Flightradar24LiveResponse.class);
            return response != null && response.data() != null ? response.data() : List.of();
        } catch (Exception e) {
            log.warn("Flightradar24 live-positions request failed: {}", e.getMessage());
            return List.of();
        }
    }
}
