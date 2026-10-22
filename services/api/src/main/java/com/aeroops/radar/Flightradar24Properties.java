package com.aeroops.radar;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config for the Flightradar24 API live-position adapter — unlike com.aeroops.feed's
 * providers (OpenSky/FlightAware), this never writes to flight_leg: it's a read-only,
 * on-demand proxy for ambient aircraft positions (lat/lon/altitude/speed/heading) around
 * one configured airport, rendered on a live map. No persistence, no ingestion.
 *
 * <p>The request/response shape in this package IS verified against a real response (the
 * supplied API token resolved against https://fr24api.flightradar24.com, confirmed
 * 2026-10-22) — but that token is a <strong>Sandbox-tier</strong> key: three different
 * {@code bounds} values (including an empty-ocean box with no real traffic) all returned
 * the exact same fixed example aircraft, confirming the Sandbox tier returns static
 * example data regardless of query parameters, not real live positions. The JSON field
 * names below are real and confirmed; whether {@code bounds} (or the hypothesized
 * {@code airports} filter) actually filters correctly on a paid live-data plan is NOT
 * verified — Sandbox ignores both. Re-verify once upgraded to a live-data plan.
 *
 * <p>Disabled by default — enabling with no token just logs a warning once, matching
 * {@code OpenSkyFeedProperties}'s {@code hasCredentials()} convention.
 */
@ConfigurationProperties(prefix = "aeroops.flightradar24")
public class Flightradar24Properties {

    private boolean enabled = false;
    private String apiToken = "";
    /** "north,south,west,east" in decimal degrees. Default is a box around OMDB/DXB. Confirmed
     * accepted (HTTP 200) by the live API; NOT confirmed to actually filter results — see
     * class javadoc (Sandbox ignores it). */
    private String bounds = "25.35,25.15,55.25,55.45";
    /** Minimum time between real upstream calls; a request inside this window is served
     * from the in-memory cache instead, so N browser polls don't multiply paid API credit
     * usage. Should be >= the frontend's own polling interval. */
    private long cacheTtlMs = 10_000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getApiToken() {
        return apiToken;
    }

    public void setApiToken(String apiToken) {
        this.apiToken = apiToken;
    }

    public String getBounds() {
        return bounds;
    }

    public void setBounds(String bounds) {
        this.bounds = bounds;
    }

    public long getCacheTtlMs() {
        return cacheTtlMs;
    }

    public void setCacheTtlMs(long cacheTtlMs) {
        this.cacheTtlMs = cacheTtlMs;
    }

    public boolean hasCredentials() {
        return apiToken != null && !apiToken.isBlank();
    }
}
