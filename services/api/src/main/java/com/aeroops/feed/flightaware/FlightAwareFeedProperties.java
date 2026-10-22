package com.aeroops.feed.flightaware;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config for the FlightAware AeroAPI real-world flight-data adapter — a second, parallel,
 * opt-in provider alongside {@code com.aeroops.feed.opensky}, not the roadmap's "approved
 * partner feed." See docs/AEROOPS_EXECUTION_PLAN_PHASE7.md for the full writeup, including
 * the standing caveat that repeats across every class in this package: FlightAware's actual
 * API reference (exact endpoint paths, JSON field names, pagination/rate-limit shape) sits
 * behind a developer-portal login this project could not access during development — the
 * request/response shapes in this package are a best-effort hypothesis from FlightAware's
 * public marketing page and general airline-data conventions, NOT verified against a real
 * response. Confirm against live traffic before trusting this in anything but a demo.
 *
 * <p>Disabled, and with a blank API key, by default — enabling with no key configured logs
 * a warning once and leaves the feed inactive, matching {@code OpenSkyFeedProperties}'s
 * {@code hasCredentials()} convention.
 */
@ConfigurationProperties(prefix = "aeroops.flightaware-feed")
public class FlightAwareFeedProperties {

    private boolean enabled = false;
    private String apiKey = "";
    private String airportIcao = "OMDB";
    private String tenantId = "demo-airport";
    private String source = "FLIGHTAWARE";
    private long pollIntervalMs = 3_600_000L;
    /** How many hours either side of "now" to request arrivals/departures for. */
    private int importWindowHours = 24;
    /** Pairing rule (see TurnaroundPairingService): the maximum gap allowed between an
     * inbound flight's actual on-block and an outbound flight's scheduled/actual off-block
     * for the two to be proposed as the same aircraft's turnaround. */
    private int maxTurnaroundIntervalMinutes = 240;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getAirportIcao() {
        return airportIcao;
    }

    public void setAirportIcao(String airportIcao) {
        this.airportIcao = airportIcao;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public long getPollIntervalMs() {
        return pollIntervalMs;
    }

    public void setPollIntervalMs(long pollIntervalMs) {
        this.pollIntervalMs = pollIntervalMs;
    }

    public int getImportWindowHours() {
        return importWindowHours;
    }

    public void setImportWindowHours(int importWindowHours) {
        this.importWindowHours = importWindowHours;
    }

    public int getMaxTurnaroundIntervalMinutes() {
        return maxTurnaroundIntervalMinutes;
    }

    public void setMaxTurnaroundIntervalMinutes(int maxTurnaroundIntervalMinutes) {
        this.maxTurnaroundIntervalMinutes = maxTurnaroundIntervalMinutes;
    }

    public boolean hasCredentials() {
        return apiKey != null && !apiKey.isBlank();
    }
}
