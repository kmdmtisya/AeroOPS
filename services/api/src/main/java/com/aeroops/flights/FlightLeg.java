package com.aeroops.flights;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "flight_leg")
public class FlightLeg {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Column(name = "source_system", nullable = false)
    private String sourceSystem;

    @Column(nullable = false)
    private String carrier;

    @Column(name = "flight_number", nullable = false)
    private String flightNumber;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Column(nullable = false)
    private String origin;

    @Column(nullable = false)
    private String destination;

    @Column(name = "scheduled_on_block")
    private Instant scheduledOnBlock;

    @Column(name = "estimated_on_block")
    private Instant estimatedOnBlock;

    @Column(name = "actual_on_block")
    private Instant actualOnBlock;

    @Column(name = "scheduled_off_block")
    private Instant scheduledOffBlock;

    @Column(name = "estimated_off_block")
    private Instant estimatedOffBlock;

    @Column(name = "actual_off_block")
    private Instant actualOffBlock;

    @Column(nullable = false)
    private String lifecycle;

    // --- FlightAware-era fields (see FlightEventPayload's javadoc) — all nullable; a null
    // here means "no source has reported this yet," never "known to be empty." ---

    @Column(name = "airline_name")
    private String airlineName;

    @Column(name = "airline_iata")
    private String airlineIata;

    @Column(name = "airline_icao")
    private String airlineIcao;

    private String callsign;

    /** Comma-separated flight-number strings — see V8 migration's comment on why this
     * isn't a real array/JSON column. */
    private String codeshares;

    @Column(name = "aircraft_registration")
    private String aircraftRegistration;

    @Column(name = "aircraft_type")
    private String aircraftType;

    /** Flight-level descriptive fields only — deliberately not linked to Stand/
     * StandAssignment. See FlightEventPayload's javadoc and docs/AEROOPS_EXECUTION_PLAN_PHASE7.md. */
    @Column(name = "origin_terminal")
    private String originTerminal;

    @Column(name = "destination_terminal")
    private String destinationTerminal;

    @Column(name = "origin_gate")
    private String originGate;

    @Column(name = "destination_gate")
    private String destinationGate;

    /** OFF (wheels-up) — see FlightEventPayload's javadoc for the OUT/OFF/ON/IN mapping. */
    @Column(name = "scheduled_takeoff")
    private Instant scheduledTakeoff;

    @Column(name = "estimated_takeoff")
    private Instant estimatedTakeoff;

    @Column(name = "actual_takeoff")
    private Instant actualTakeoff;

    /** ON (wheels-down). */
    @Column(name = "scheduled_landing")
    private Instant scheduledLanding;

    @Column(name = "estimated_landing")
    private Instant estimatedLanding;

    @Column(name = "actual_landing")
    private Instant actualLanding;

    @Column(name = "provider_status")
    private String providerStatus;

    @Column(nullable = false)
    private boolean cancelled = false;

    @Column(nullable = false)
    private boolean diverted = false;

    /** Comma-separated field names (this entity's Java field names) that
     * {@link #applyProviderUpdate} must never overwrite — the field-ownership guard for
     * "external feeds cannot silently overwrite authorized manual corrections." No UI
     * writes this yet; see V8 migration's comment. */
    @Column(name = "locked_fields")
    private String lockedFields;

    @Version
    private long version;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    /**
     * occurred_at of the last ingested event actually applied to this row (as opposed to
     * received_at), used to reject an out-of-order replay without regressing already-applied
     * fields. Null until the first event lands.
     */
    @Column(name = "last_event_occurred_at")
    private Instant lastEventOccurredAt;

    protected FlightLeg() {
        // JPA
    }

    public static FlightLeg createFromEvent(UUID id, String tenantId, String sourceSystem,
                                             FlightEventPayload payload, Instant occurredAt) {
        FlightLeg leg = new FlightLeg();
        leg.id = id;
        leg.tenantId = tenantId;
        leg.sourceSystem = sourceSystem;
        leg.externalId = payload.externalId();
        leg.carrier = payload.carrier();
        leg.flightNumber = payload.flightNumber();
        leg.serviceDate = payload.serviceDate();
        leg.origin = payload.origin();
        leg.destination = payload.destination();
        leg.lifecycle = payload.lifecycle();
        leg.scheduledOnBlock = payload.scheduledOnBlock();
        leg.estimatedOnBlock = payload.estimatedOnBlock();
        leg.actualOnBlock = payload.actualOnBlock();
        leg.scheduledOffBlock = payload.scheduledOffBlock();
        leg.estimatedOffBlock = payload.estimatedOffBlock();
        leg.actualOffBlock = payload.actualOffBlock();
        leg.airlineName = payload.airlineName();
        leg.airlineIata = payload.airlineIata();
        leg.airlineIcao = payload.airlineIcao();
        leg.callsign = payload.callsign();
        leg.codeshares = joinCodeshares(payload.codeshares());
        leg.aircraftRegistration = payload.aircraftRegistration();
        leg.aircraftType = payload.aircraftType();
        leg.originTerminal = payload.originTerminal();
        leg.destinationTerminal = payload.destinationTerminal();
        leg.originGate = payload.originGate();
        leg.destinationGate = payload.destinationGate();
        leg.scheduledTakeoff = payload.scheduledTakeoff();
        leg.estimatedTakeoff = payload.estimatedTakeoff();
        leg.actualTakeoff = payload.actualTakeoff();
        leg.scheduledLanding = payload.scheduledLanding();
        leg.estimatedLanding = payload.estimatedLanding();
        leg.actualLanding = payload.actualLanding();
        leg.providerStatus = payload.providerStatus();
        leg.cancelled = Boolean.TRUE.equals(payload.cancelled());
        leg.diverted = Boolean.TRUE.equals(payload.diverted());
        leg.lastEventOccurredAt = occurredAt;
        return leg;
    }

    /**
     * Applies an incoming event's fields on top of this row, per the roadmap's source-lineage
     * rule: an event older than the last one actually applied is ignored outright (returns
     * false, no fields touched), and within an applied event a field left null in the payload
     * never overwrites an existing value. Delegates every field-level write through {@link
     * #applyProviderUpdate} so the two rules (out-of-order rejection, locked-field protection)
     * stay in one place rather than duplicated per call site.
     */
    public boolean applyUpdate(FlightEventPayload payload, Instant occurredAt) {
        if (lastEventOccurredAt != null && occurredAt.isBefore(lastEventOccurredAt)) {
            return false;
        }
        applyProviderUpdate(payload);
        this.lastEventOccurredAt = occurredAt;
        return true;
    }

    /**
     * Field-by-field merge of an incoming payload: a null field is always left untouched
     * (the pre-existing rule), and a non-null field is also left untouched if its Java field
     * name appears in {@link #lockedFields} — the mechanism that lets an authorized manual
     * correction survive a later provider sync. Package-visible rather than private so
     * {@link #applyUpdate} can call it without duplicating the locked-field check, and so a
     * future correction workflow can call it directly if needed.
     */
    void applyProviderUpdate(FlightEventPayload payload) {
        Set<String> locked = lockedFieldSet();

        if (payload.lifecycle() != null && !locked.contains("lifecycle")) this.lifecycle = payload.lifecycle();
        if (payload.scheduledOnBlock() != null && !locked.contains("scheduledOnBlock")) this.scheduledOnBlock = payload.scheduledOnBlock();
        if (payload.estimatedOnBlock() != null && !locked.contains("estimatedOnBlock")) this.estimatedOnBlock = payload.estimatedOnBlock();
        if (payload.actualOnBlock() != null && !locked.contains("actualOnBlock")) this.actualOnBlock = payload.actualOnBlock();
        if (payload.scheduledOffBlock() != null && !locked.contains("scheduledOffBlock")) this.scheduledOffBlock = payload.scheduledOffBlock();
        if (payload.estimatedOffBlock() != null && !locked.contains("estimatedOffBlock")) this.estimatedOffBlock = payload.estimatedOffBlock();
        if (payload.actualOffBlock() != null && !locked.contains("actualOffBlock")) this.actualOffBlock = payload.actualOffBlock();

        if (payload.airlineName() != null && !locked.contains("airlineName")) this.airlineName = payload.airlineName();
        if (payload.airlineIata() != null && !locked.contains("airlineIata")) this.airlineIata = payload.airlineIata();
        if (payload.airlineIcao() != null && !locked.contains("airlineIcao")) this.airlineIcao = payload.airlineIcao();
        if (payload.callsign() != null && !locked.contains("callsign")) this.callsign = payload.callsign();
        if (payload.codeshares() != null && !locked.contains("codeshares")) this.codeshares = joinCodeshares(payload.codeshares());
        if (payload.aircraftRegistration() != null && !locked.contains("aircraftRegistration")) this.aircraftRegistration = payload.aircraftRegistration();
        if (payload.aircraftType() != null && !locked.contains("aircraftType")) this.aircraftType = payload.aircraftType();
        if (payload.originTerminal() != null && !locked.contains("originTerminal")) this.originTerminal = payload.originTerminal();
        if (payload.destinationTerminal() != null && !locked.contains("destinationTerminal")) this.destinationTerminal = payload.destinationTerminal();
        if (payload.originGate() != null && !locked.contains("originGate")) this.originGate = payload.originGate();
        if (payload.destinationGate() != null && !locked.contains("destinationGate")) this.destinationGate = payload.destinationGate();
        if (payload.scheduledTakeoff() != null && !locked.contains("scheduledTakeoff")) this.scheduledTakeoff = payload.scheduledTakeoff();
        if (payload.estimatedTakeoff() != null && !locked.contains("estimatedTakeoff")) this.estimatedTakeoff = payload.estimatedTakeoff();
        if (payload.actualTakeoff() != null && !locked.contains("actualTakeoff")) this.actualTakeoff = payload.actualTakeoff();
        if (payload.scheduledLanding() != null && !locked.contains("scheduledLanding")) this.scheduledLanding = payload.scheduledLanding();
        if (payload.estimatedLanding() != null && !locked.contains("estimatedLanding")) this.estimatedLanding = payload.estimatedLanding();
        if (payload.actualLanding() != null && !locked.contains("actualLanding")) this.actualLanding = payload.actualLanding();
        if (payload.providerStatus() != null && !locked.contains("providerStatus")) this.providerStatus = payload.providerStatus();
        if (payload.cancelled() != null && !locked.contains("cancelled")) this.cancelled = payload.cancelled();
        if (payload.diverted() != null && !locked.contains("diverted")) this.diverted = payload.diverted();
    }

    private Set<String> lockedFieldSet() {
        if (lockedFields == null || lockedFields.isBlank()) return Set.of();
        return Arrays.stream(lockedFields.split(",")).map(String::trim).collect(Collectors.toSet());
    }

    private static String joinCodeshares(List<String> codeshares) {
        if (codeshares == null || codeshares.isEmpty()) return null;
        return String.join(",", codeshares);
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getSourceSystem() {
        return sourceSystem;
    }

    public String getCarrier() {
        return carrier;
    }

    public String getFlightNumber() {
        return flightNumber;
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    public String getOrigin() {
        return origin;
    }

    public String getDestination() {
        return destination;
    }

    public Instant getScheduledOnBlock() {
        return scheduledOnBlock;
    }

    public Instant getEstimatedOnBlock() {
        return estimatedOnBlock;
    }

    public Instant getActualOnBlock() {
        return actualOnBlock;
    }

    public Instant getScheduledOffBlock() {
        return scheduledOffBlock;
    }

    public Instant getEstimatedOffBlock() {
        return estimatedOffBlock;
    }

    public Instant getActualOffBlock() {
        return actualOffBlock;
    }

    public String getLifecycle() {
        return lifecycle;
    }

    public String getAirlineName() {
        return airlineName;
    }

    public String getAirlineIata() {
        return airlineIata;
    }

    public String getAirlineIcao() {
        return airlineIcao;
    }

    public String getCallsign() {
        return callsign;
    }

    public List<String> getCodeshares() {
        return codeshares == null || codeshares.isBlank() ? List.of() : Arrays.asList(codeshares.split(","));
    }

    public String getAircraftRegistration() {
        return aircraftRegistration;
    }

    public String getAircraftType() {
        return aircraftType;
    }

    public String getOriginTerminal() {
        return originTerminal;
    }

    public String getDestinationTerminal() {
        return destinationTerminal;
    }

    public String getOriginGate() {
        return originGate;
    }

    public String getDestinationGate() {
        return destinationGate;
    }

    public Instant getScheduledTakeoff() {
        return scheduledTakeoff;
    }

    public Instant getEstimatedTakeoff() {
        return estimatedTakeoff;
    }

    public Instant getActualTakeoff() {
        return actualTakeoff;
    }

    public Instant getScheduledLanding() {
        return scheduledLanding;
    }

    public Instant getEstimatedLanding() {
        return estimatedLanding;
    }

    public Instant getActualLanding() {
        return actualLanding;
    }

    public String getProviderStatus() {
        return providerStatus;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public boolean isDiverted() {
        return diverted;
    }

    public String getLockedFields() {
        return lockedFields;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public Instant getLastEventOccurredAt() {
        return lastEventOccurredAt;
    }
}
