package com.aeroops.resourcing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Anchors resource planning/reporting to one aircraft's airport visit, without duplicating
 * {@code flight_leg} or {@code turnaround_pairing}. Created on first access (get-or-create
 * keyed by flightLegId), not pre-seeded for every flight. The {@code *Snapshot} fields
 * capture what mattered at creation/last-acknowledgement time; {@link #needsImpactReview}
 * compares them against the live FlightLeg on every read rather than via an ingestion hook —
 * see VisitResourceService.
 */
@Entity
@Table(name = "aircraft_visit")
public class AircraftVisit {

    public static final String LIFECYCLE_OPEN = "OPEN";
    public static final String LIFECYCLE_CLOSED = "CLOSED";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "flight_leg_id", nullable = false)
    private UUID flightLegId;

    @Column(name = "pairing_id")
    private UUID pairingId;

    @Column(name = "aircraft_registration_snapshot")
    private String aircraftRegistrationSnapshot;

    @Column(name = "scheduled_on_block_snapshot")
    private Instant scheduledOnBlockSnapshot;

    @Column(name = "origin_terminal_snapshot")
    private String originTerminalSnapshot;

    @Column(name = "destination_terminal_snapshot")
    private String destinationTerminalSnapshot;

    @Column(nullable = false)
    private String lifecycle;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    protected AircraftVisit() {
        // JPA
    }

    private AircraftVisit(UUID id, String tenantId, UUID flightLegId, UUID pairingId,
                           String aircraftRegistrationSnapshot, Instant scheduledOnBlockSnapshot,
                           String originTerminalSnapshot, String destinationTerminalSnapshot) {
        this.id = id;
        this.tenantId = tenantId;
        this.flightLegId = flightLegId;
        this.pairingId = pairingId;
        this.aircraftRegistrationSnapshot = aircraftRegistrationSnapshot;
        this.scheduledOnBlockSnapshot = scheduledOnBlockSnapshot;
        this.originTerminalSnapshot = originTerminalSnapshot;
        this.destinationTerminalSnapshot = destinationTerminalSnapshot;
        this.lifecycle = LIFECYCLE_OPEN;
        this.acknowledgedAt = Instant.now();
    }

    public static AircraftVisit open(String tenantId, UUID flightLegId, UUID pairingId,
                                      String aircraftRegistration, Instant scheduledOnBlock,
                                      String originTerminal, String destinationTerminal) {
        return new AircraftVisit(UUID.randomUUID(), tenantId, flightLegId, pairingId,
                aircraftRegistration, scheduledOnBlock, originTerminal, destinationTerminal);
    }

    /** Re-snapshots the drifted fields and marks the drift acknowledged. Never relocates or
     * cancels existing allocations — that stays an explicit, separate user action. */
    public void acknowledgeDrift(String aircraftRegistration, Instant scheduledOnBlock,
                                  String originTerminal, String destinationTerminal) {
        this.aircraftRegistrationSnapshot = aircraftRegistration;
        this.scheduledOnBlockSnapshot = scheduledOnBlock;
        this.originTerminalSnapshot = originTerminal;
        this.destinationTerminalSnapshot = destinationTerminal;
        this.acknowledgedAt = Instant.now();
    }

    public void setPairingId(UUID pairingId) {
        this.pairingId = pairingId;
    }

    public void close() {
        this.lifecycle = LIFECYCLE_CLOSED;
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getFlightLegId() {
        return flightLegId;
    }

    public UUID getPairingId() {
        return pairingId;
    }

    public String getAircraftRegistrationSnapshot() {
        return aircraftRegistrationSnapshot;
    }

    public Instant getScheduledOnBlockSnapshot() {
        return scheduledOnBlockSnapshot;
    }

    public String getOriginTerminalSnapshot() {
        return originTerminalSnapshot;
    }

    public String getDestinationTerminalSnapshot() {
        return destinationTerminalSnapshot;
    }

    public String getLifecycle() {
        return lifecycle;
    }

    public Instant getAcknowledgedAt() {
        return acknowledgedAt;
    }
}
