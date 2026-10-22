package com.aeroops.feed.opensky;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config for the OpenSky Network real-world flight-data adapter — a dev/demo convenience,
 * NOT the roadmap's "approved partner feed" (that remains a separate, future, G2-gated
 * item). See docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7 for exactly what this feed does
 * and does not provide: real flight numbers/routes/actual-times for "yesterday or earlier"
 * only (OpenSky's own documented batch-processing limitation — never same-day/this-minute),
 * no scheduled/estimated times, and no stand/turnaround/incident data whatsoever.
 *
 * <p>Disabled by default; {@code clientId}/{@code clientSecret} blank by default too, so an
 * accidental {@code enabled: true} with no credentials just stays inert (logged, not thrown)
 * rather than crashing the whole application on startup.
 */
@ConfigurationProperties(prefix = "aeroops.opensky-feed")
public class OpenSkyFeedProperties {

    private boolean enabled = false;
    private String airportIcao = "OMDB";
    private String tenantId = "demo-airport";
    private String source = "OPENSKY_NETWORK";
    private String clientId = "";
    private String clientSecret = "";
    private long pollIntervalMs = 3_600_000L;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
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

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public long getPollIntervalMs() {
        return pollIntervalMs;
    }

    public void setPollIntervalMs(long pollIntervalMs) {
        this.pollIntervalMs = pollIntervalMs;
    }

    /** Credentials are required for the two endpoints this adapter actually calls — see
     * OpenSkyTokenClient's javadoc for why the anonymous/keyless tier isn't usable here. */
    public boolean hasCredentials() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }
}
