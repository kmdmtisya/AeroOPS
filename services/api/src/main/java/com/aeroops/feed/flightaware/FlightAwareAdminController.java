package com.aeroops.feed.flightaware;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Admin-only visibility and manual-refresh control for the FlightAware feed, per the
 * request's §8/§9 requirements: "manual refresh with permission and cooldown," "health
 * metrics and last successful sync," "show connection health without displaying secrets."
 * Tenant-admin only (stricter than the controller/planner/tenant-admin set used by
 * operational mutations elsewhere — this is an integration-configuration surface, not an
 * operational one, matching the Administration page's existing tenant-admin-only gating).
 */
@RestController
public class FlightAwareAdminController {

    private static final long COOLDOWN_MS = 60_000L;

    private final FlightAwareFeedScheduler scheduler;
    private final FlightAwareFeedProperties properties;
    private final AtomicReference<Instant> lastManualRefreshAt = new AtomicReference<>();

    public FlightAwareAdminController(FlightAwareFeedScheduler scheduler, FlightAwareFeedProperties properties) {
        this.scheduler = scheduler;
        this.properties = properties;
    }

    @GetMapping("/v1/admin/flightaware/status")
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public FlightAwareStatusView status() {
        return new FlightAwareStatusView(
                properties.isEnabled(),
                properties.hasCredentials(),
                properties.getAirportIcao(),
                properties.getPollIntervalMs(),
                properties.getImportWindowHours(),
                scheduler.getLastSuccessfulSyncAt(),
                scheduler.getLastErrorMessage(),
                scheduler.isSyncInProgress()
        );
    }

    @PostMapping("/v1/admin/flightaware/sync")
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public ResponseEntity<FlightAwareStatusView> sync() {
        Instant now = Instant.now();
        Instant last = lastManualRefreshAt.get();
        if (last != null && ChronoUnit.MILLIS.between(last, now) < COOLDOWN_MS) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(status());
        }
        if (!properties.isEnabled() || !properties.hasCredentials()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(status());
        }

        lastManualRefreshAt.set(now);
        scheduler.runSync();
        return ResponseEntity.ok(status());
    }
}
