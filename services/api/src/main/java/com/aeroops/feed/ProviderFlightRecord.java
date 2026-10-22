package com.aeroops.feed;

import java.time.Instant;
import java.util.List;

/**
 * Provider-agnostic normalized flight record — the one shape every real-world flight-data
 * adapter (currently {@code com.aeroops.feed.opensky}, {@code com.aeroops.feed.flightaware};
 * a future AirLabs adapter per docs/AEROOPS_EXECUTION_PLAN_PHASE7.md) maps its own raw
 * provider response into, before anything touches the ingestion pipeline or domain model.
 *
 * <p>Keeping this separate from {@link com.aeroops.flights.FlightEventPayload} (the actual
 * ingestion contract) means a provider's own JSON mapper only ever needs to produce this one
 * record — the one place that knows how to turn it into a {@code FlightEventPayload} is
 * {@link ProviderFlightRecordMapper}, shared by every provider. Adding AirLabs later means
 * writing an AirLabs client + an AirLabs-record-to-ProviderFlightRecord mapper; nothing about
 * ingestion, the domain model, or the UI needs to change.
 *
 * <p>Every field is nullable except {@code provider}/{@code providerFlightId}/{@code origin}/
 * {@code destination} — a provider that doesn't carry a field (e.g. OpenSky has no airline
 * name) simply leaves it null, and that null is preserved all the way through rather than
 * guessed at any layer.
 */
public record ProviderFlightRecord(
        String provider,
        String providerFlightId,
        String airlineName,
        String airlineIata,
        String airlineIcao,
        String flightNumber,
        String callsign,
        List<String> codeshares,
        String origin,
        String destination,
        String aircraftRegistration,
        String aircraftType,
        String originTerminal,
        String destinationTerminal,
        String originGate,
        String destinationGate,
        Instant scheduledOut,
        Instant estimatedOut,
        Instant actualOut,
        Instant scheduledOff,
        Instant estimatedOff,
        Instant actualOff,
        Instant scheduledOn,
        Instant estimatedOn,
        Instant actualOn,
        Instant scheduledIn,
        Instant estimatedIn,
        Instant actualIn,
        String status,
        boolean cancelled,
        boolean diverted,
        Instant sourceTimestamp
) {
}
