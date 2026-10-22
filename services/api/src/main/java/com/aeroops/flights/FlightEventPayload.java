package com.aeroops.flights;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Canonical flight payload carried inside an InboundEventEnvelope with event_type=flight.update.
 * Mirrors packages/contracts/flight-event.schema.json exactly — keep both in sync by hand,
 * since this module has no schema-validation-from-JSON-Schema wiring yet.
 *
 * <p>Fields below {@code lifecycle} were added for the FlightAware AeroAPI adapter (see
 * {@code com.aeroops.feed.flightaware} and docs/AEROOPS_EXECUTION_PLAN_PHASE7.md) and are
 * all optional/nullable — {@code null} means "this source doesn't carry this field" and,
 * per {@link FlightLeg#applyUpdate}'s existing rule, never overwrites an already-known value.
 * OUT/IN remain the pre-existing {@code scheduled/estimated/actual_off_block}/{@code
 * _on_block} fields above; {@code *Takeoff}/{@code *Landing} are the new OFF/ON concepts.
 */
public record FlightEventPayload(
        @JsonProperty("external_id") String externalId,
        @JsonProperty("carrier") String carrier,
        @JsonProperty("flight_number") String flightNumber,
        @JsonProperty("service_date") LocalDate serviceDate,
        @JsonProperty("origin") String origin,
        @JsonProperty("destination") String destination,
        @JsonProperty("scheduled_on_block") Instant scheduledOnBlock,
        @JsonProperty("estimated_on_block") Instant estimatedOnBlock,
        @JsonProperty("actual_on_block") Instant actualOnBlock,
        @JsonProperty("scheduled_off_block") Instant scheduledOffBlock,
        @JsonProperty("estimated_off_block") Instant estimatedOffBlock,
        @JsonProperty("actual_off_block") Instant actualOffBlock,
        @JsonProperty("lifecycle") String lifecycle,
        @JsonProperty("airline_name") String airlineName,
        @JsonProperty("airline_iata") String airlineIata,
        @JsonProperty("airline_icao") String airlineIcao,
        @JsonProperty("callsign") String callsign,
        @JsonProperty("codeshares") List<String> codeshares,
        @JsonProperty("aircraft_registration") String aircraftRegistration,
        @JsonProperty("aircraft_type") String aircraftType,
        @JsonProperty("origin_terminal") String originTerminal,
        @JsonProperty("destination_terminal") String destinationTerminal,
        @JsonProperty("origin_gate") String originGate,
        @JsonProperty("destination_gate") String destinationGate,
        @JsonProperty("scheduled_takeoff") Instant scheduledTakeoff,
        @JsonProperty("estimated_takeoff") Instant estimatedTakeoff,
        @JsonProperty("actual_takeoff") Instant actualTakeoff,
        @JsonProperty("scheduled_landing") Instant scheduledLanding,
        @JsonProperty("estimated_landing") Instant estimatedLanding,
        @JsonProperty("actual_landing") Instant actualLanding,
        @JsonProperty("provider_status") String providerStatus,
        @JsonProperty("cancelled") Boolean cancelled,
        @JsonProperty("diverted") Boolean diverted
) {
    public static final Set<String> VALID_LIFECYCLES = Set.of(
            "SCHEDULED", "INBOUND", "ON_BLOCK", "TURNAROUND", "READY", "OFF_BLOCK", "CANCELLED");

    /**
     * Pre-FlightAware constructor shape, kept so every existing caller (SimulatedFeedScheduler,
     * OpenSkyFlightMapper, and tests) compiles unchanged — all FlightAware-era fields default
     * to null ("not provided by this source"), consistent with how a real OpenSky/simulated
     * payload genuinely doesn't carry them.
     */
    public FlightEventPayload(String externalId, String carrier, String flightNumber, LocalDate serviceDate,
                               String origin, String destination, Instant scheduledOnBlock, Instant estimatedOnBlock,
                               Instant actualOnBlock, Instant scheduledOffBlock, Instant estimatedOffBlock,
                               Instant actualOffBlock, String lifecycle) {
        this(externalId, carrier, flightNumber, serviceDate, origin, destination,
                scheduledOnBlock, estimatedOnBlock, actualOnBlock, scheduledOffBlock, estimatedOffBlock, actualOffBlock,
                lifecycle, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null);
    }

    /**
     * Returns a human-readable reason this payload is invalid, or null if it's acceptable.
     * Manual validation (rather than bean-validation cascading through the envelope's raw
     * JsonNode payload) keeps the rejection reason readable for the source_event audit trail.
     */
    public String validate() {
        if (isBlank(externalId)) return "external_id is required";
        if (isBlank(carrier)) return "carrier is required";
        if (isBlank(flightNumber)) return "flight_number is required";
        if (serviceDate == null) return "service_date is required";
        if (isBlank(origin)) return "origin is required";
        if (isBlank(destination)) return "destination is required";
        if (isBlank(lifecycle)) return "lifecycle is required";
        if (!VALID_LIFECYCLES.contains(lifecycle)) return "lifecycle must be one of " + VALID_LIFECYCLES;
        return null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
