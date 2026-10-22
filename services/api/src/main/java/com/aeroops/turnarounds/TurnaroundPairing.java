package com.aeroops.turnarounds;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * A proposed (or confirmed/rejected/unlinked) link between an inbound and outbound flight
 * of the same aircraft, used to compute real turnaround duration — see
 * {@link TurnaroundPairingService} and docs/AEROOPS_EXECUTION_PLAN_PHASE7.md. Always starts
 * as a human-reviewable {@code PROPOSED} row, matching the "no auto-assignment" convention
 * already established by {@code com.aeroops.stands.StandAssignment}.
 */
@Entity
@Table(name = "turnaround_pairing")
public class TurnaroundPairing {

    public static final String STATUS_PROPOSED = "PROPOSED";
    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_UNLINKED = "UNLINKED";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "inbound_flight_id", nullable = false)
    private UUID inboundFlightId;

    @Column(name = "outbound_flight_id", nullable = false)
    private UUID outboundFlightId;

    @Column(name = "aircraft_registration", nullable = false)
    private String aircraftRegistration;

    @Column(name = "airport_icao", nullable = false)
    private String airportIcao;

    @Column(nullable = false)
    private String status;

    @Column(name = "confirmed_by")
    private String confirmedBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @CreationTimestamp
    @Column(name = "created_at")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    protected TurnaroundPairing() {
        // JPA
    }

    private TurnaroundPairing(UUID id, String tenantId, UUID inboundFlightId, UUID outboundFlightId,
                               String aircraftRegistration, String airportIcao) {
        this.id = id;
        this.tenantId = tenantId;
        this.inboundFlightId = inboundFlightId;
        this.outboundFlightId = outboundFlightId;
        this.aircraftRegistration = aircraftRegistration;
        this.airportIcao = airportIcao;
        this.status = STATUS_PROPOSED;
    }

    public static TurnaroundPairing propose(String tenantId, UUID inboundFlightId, UUID outboundFlightId,
                                             String aircraftRegistration, String airportIcao) {
        return new TurnaroundPairing(UUID.randomUUID(), tenantId, inboundFlightId, outboundFlightId,
                aircraftRegistration, airportIcao);
    }

    public void confirm(String actor, Instant now) {
        this.status = STATUS_CONFIRMED;
        this.confirmedBy = actor;
        this.confirmedAt = now;
    }

    public void reject() {
        this.status = STATUS_REJECTED;
    }

    public void unlink() {
        this.status = STATUS_UNLINKED;
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getInboundFlightId() {
        return inboundFlightId;
    }

    public UUID getOutboundFlightId() {
        return outboundFlightId;
    }

    public String getAircraftRegistration() {
        return aircraftRegistration;
    }

    public String getAirportIcao() {
        return airportIcao;
    }

    public String getStatus() {
        return status;
    }

    public String getConfirmedBy() {
        return confirmedBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
