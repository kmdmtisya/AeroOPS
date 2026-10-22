package com.aeroops.feed.flightradar24;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config for the Flightradar24-as-flight-feed adapter — a THIRD, parallel, opt-in
 * {@code ProviderFlightRecord} source alongside {@code com.aeroops.feed.opensky} and
 * {@code com.aeroops.feed.flightaware}. Credentials and the geographic {@code bounds}
 * filter are NOT duplicated here — this reuses {@code com.aeroops.radar.Flightradar24Client}
 * and {@code com.aeroops.radar.Flightradar24Properties} (the same account, same live-
 * positions endpoint already backing the live radar page) so there is exactly one place
 * that holds the real API token. This properties bean only controls whether THIS feed
 * (writing into flight_leg) is active — independently of whether the radar page's
 * read-only proxy is active, same "two independent toggles, one shared credential"
 * convention as DEV_AUTH_BYPASS's backend/frontend split.
 *
 * <p>See docs/AEROOPS_EXECUTION_PLAN_PHASE9.md for the full caveat list: the supplied
 * token is Sandbox-tier, so every flight this feed ingests is the same fixed example
 * aircraft (e.g. a Lisbon-area SAS flight) — not real DXB traffic — until upgraded to a
 * paid live-data plan. Also: Flightradar24's live-positions response has no scheduled-
 * time, terminal, or gate fields at all, so this feed can only ever populate airline/
 * aircraft/route/callsign/an approximate arrival-time fields — Gates &amp; Stands assignment
 * remains entirely human-initiated regardless of this feed, same as every other provider.
 */
@ConfigurationProperties(prefix = "aeroops.flightradar24-feed")
public class Flightradar24FeedProperties {

    private boolean enabled = false;
    private String tenantId = "demo-airport";
    private String source = "FLIGHTRADAR24";
    private long pollIntervalMs = 60_000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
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
}
