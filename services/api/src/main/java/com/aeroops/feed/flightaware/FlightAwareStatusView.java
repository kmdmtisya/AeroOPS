package com.aeroops.feed.flightaware;

import java.time.Instant;

/** Connection-health projection for the Administration page — deliberately never includes
 * the API key, per the request's "show connection health without displaying secrets." */
public record FlightAwareStatusView(
        boolean enabled,
        boolean hasCredentials,
        String airportIcao,
        long pollIntervalMs,
        int importWindowHours,
        Instant lastSuccessfulSyncAt,
        String lastErrorMessage,
        boolean syncInProgress
) {
}
