package com.aeroops.radar;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Read-only, on-demand proxy for live aircraft positions — no persistence, no tenant
 * scoping (there is no tenant-owned row here, just ambient traffic around one configured
 * airport box). Every browser's poll hits this endpoint; a short in-memory cache (TTL =
 * {@code aeroops.flightradar24.cache-ttl-ms}) keeps that from multiplying real, paid
 * Flightradar24 API calls per connected viewer.
 */
@RestController
public class LivePositionsController {

    private final Flightradar24Client client;
    private final Flightradar24Properties properties;
    private final AtomicReference<CachedPositions> cache = new AtomicReference<>();

    private record CachedPositions(Instant fetchedAt, List<LivePositionView> positions) {
    }

    public LivePositionsController(Flightradar24Client client, Flightradar24Properties properties) {
        this.client = client;
        this.properties = properties;
    }

    @GetMapping("/v1/live-positions")
    public LivePositionsView get() {
        if (!properties.isEnabled() || !properties.hasCredentials()) {
            return LivePositionsView.unavailable(properties.isEnabled(), properties.hasCredentials(), properties.getBounds());
        }

        Instant now = Instant.now();
        CachedPositions cached = cache.get();
        if (cached != null && Duration.between(cached.fetchedAt(), now).toMillis() < properties.getCacheTtlMs()) {
            return LivePositionsView.of(cached.positions(), cached.fetchedAt(), properties.getBounds());
        }

        List<LivePositionView> mapped = client.fetchLivePositions(properties.getBounds()).stream()
                .map(Flightradar24PositionMapper::map)
                .flatMap(Optional::stream)
                .toList();
        cache.set(new CachedPositions(now, mapped));
        return LivePositionsView.of(mapped, now, properties.getBounds());
    }
}
