package com.aeroops.radar;

import java.time.Instant;
import java.util.List;

/** Full response of GET /v1/live-positions. */
public record LivePositionsView(
        List<LivePositionView> positions,
        boolean enabled,
        boolean hasCredentials,
        Instant fetchedAt,
        String bounds
) {
    public static LivePositionsView unavailable(boolean enabled, boolean hasCredentials, String bounds) {
        return new LivePositionsView(List.of(), enabled, hasCredentials, null, bounds);
    }

    public static LivePositionsView of(List<LivePositionView> positions, Instant fetchedAt, String bounds) {
        return new LivePositionsView(positions, true, true, fetchedAt, bounds);
    }
}
