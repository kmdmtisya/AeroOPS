package com.aeroops.flights;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * API projection of a FlightLeg. Keeps scheduled/estimated/actual explicitly separate
 * per docs/AEROOPS_SYSTEM_DESIGN.md section 5 — never collapse them into one "time" field.
 *
 * <p>Fields from {@code airlineName} onward were added for the FlightAware AeroAPI adapter
 * (see docs/AEROOPS_EXECUTION_PLAN_PHASE7.md) and are null/empty whenever the flight's
 * actual source doesn't carry them — the frontend renders this as an explicit "not
 * provided by source" state, never a fabricated value.
 */
public record FlightView(
        UUID id,
        String carrier,
        String flightNumber,
        LocalDate serviceDate,
        String origin,
        String destination,
        Instant scheduledOnBlock,
        Instant estimatedOnBlock,
        Instant actualOnBlock,
        Instant scheduledOffBlock,
        Instant estimatedOffBlock,
        Instant actualOffBlock,
        String lifecycle,
        String sourceSystem,
        Instant updatedAt,
        String airlineName,
        String airlineIata,
        String airlineIcao,
        String callsign,
        List<String> codeshares,
        String aircraftRegistration,
        String aircraftType,
        String originTerminal,
        String destinationTerminal,
        String originGate,
        String destinationGate,
        Instant scheduledTakeoff,
        Instant estimatedTakeoff,
        Instant actualTakeoff,
        Instant scheduledLanding,
        Instant estimatedLanding,
        Instant actualLanding,
        String providerStatus,
        boolean cancelled,
        boolean diverted
) {

    public static FlightView from(FlightLeg leg) {
        return new FlightView(
                leg.getId(),
                leg.getCarrier(),
                leg.getFlightNumber(),
                leg.getServiceDate(),
                leg.getOrigin(),
                leg.getDestination(),
                leg.getScheduledOnBlock(),
                leg.getEstimatedOnBlock(),
                leg.getActualOnBlock(),
                leg.getScheduledOffBlock(),
                leg.getEstimatedOffBlock(),
                leg.getActualOffBlock(),
                leg.getLifecycle(),
                leg.getSourceSystem(),
                leg.getUpdatedAt(),
                leg.getAirlineName(),
                leg.getAirlineIata(),
                leg.getAirlineIcao(),
                leg.getCallsign(),
                leg.getCodeshares(),
                leg.getAircraftRegistration(),
                leg.getAircraftType(),
                leg.getOriginTerminal(),
                leg.getDestinationTerminal(),
                leg.getOriginGate(),
                leg.getDestinationGate(),
                leg.getScheduledTakeoff(),
                leg.getEstimatedTakeoff(),
                leg.getActualTakeoff(),
                leg.getScheduledLanding(),
                leg.getEstimatedLanding(),
                leg.getActualLanding(),
                leg.getProviderStatus(),
                leg.isCancelled(),
                leg.isDiverted()
        );
    }
}
