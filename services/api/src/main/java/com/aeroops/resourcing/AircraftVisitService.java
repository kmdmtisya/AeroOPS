package com.aeroops.resourcing;

import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.TenantContext;
import com.aeroops.turnarounds.TurnaroundPairing;
import com.aeroops.turnarounds.TurnaroundPairingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Get-or-create for {@link AircraftVisit}, plus impact-review drift detection — computed on
 * every read by comparing the visit's stored snapshot against the live {@link FlightLeg}
 * (see AircraftVisit's own javadoc for why this is deliberately not an ingestion hook).
 */
@Service
public class AircraftVisitService {

    private final AircraftVisitRepository aircraftVisitRepository;
    private final FlightLegRepository flightLegRepository;
    private final TurnaroundPairingRepository turnaroundPairingRepository;

    public AircraftVisitService(AircraftVisitRepository aircraftVisitRepository,
                                 FlightLegRepository flightLegRepository,
                                 TurnaroundPairingRepository turnaroundPairingRepository) {
        this.aircraftVisitRepository = aircraftVisitRepository;
        this.flightLegRepository = flightLegRepository;
        this.turnaroundPairingRepository = turnaroundPairingRepository;
    }

    @Transactional
    public AircraftVisit getOrCreate(UUID flightLegId) {
        String tenantId = TenantContext.get();
        return aircraftVisitRepository.findByTenantIdAndFlightLegId(tenantId, flightLegId)
                .orElseGet(() -> create(tenantId, flightLegId));
    }

    private AircraftVisit create(String tenantId, UUID flightLegId) {
        FlightLeg flight = flightLegRepository.findByIdAndTenantId(flightLegId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Flight not found: " + flightLegId));
        UUID pairingId = findConfirmedPairingId(tenantId, flightLegId);
        AircraftVisit visit = AircraftVisit.open(tenantId, flightLegId, pairingId,
                flight.getAircraftRegistration(), flight.getScheduledOnBlock(),
                flight.getOriginTerminal(), flight.getDestinationTerminal());
        aircraftVisitRepository.save(visit);
        return visit;
    }

    private UUID findConfirmedPairingId(String tenantId, UUID flightLegId) {
        List<TurnaroundPairing> candidates = new java.util.ArrayList<>();
        candidates.addAll(turnaroundPairingRepository.findByTenantIdAndInboundFlightId(tenantId, flightLegId));
        candidates.addAll(turnaroundPairingRepository.findByTenantIdAndOutboundFlightId(tenantId, flightLegId));
        return candidates.stream()
                .filter(p -> TurnaroundPairing.STATUS_CONFIRMED.equals(p.getStatus()))
                .map(TurnaroundPairing::getId)
                .findFirst()
                .orElse(null);
    }

    /** True when the flight's registration, scheduled on-block time, or terminal(s) have
     * drifted from the visit's stored snapshot — the signal that drives the Aircraft
     * Resource Board's impact-review banner (spec §5: "must trigger impact review"). Never
     * auto-regenerates requirements or relocates allocations; only flags for a human. */
    public boolean needsImpactReview(AircraftVisit visit, FlightLeg flight) {
        return !Objects.equals(visit.getAircraftRegistrationSnapshot(), flight.getAircraftRegistration())
                || !Objects.equals(visit.getScheduledOnBlockSnapshot(), flight.getScheduledOnBlock())
                || !Objects.equals(visit.getOriginTerminalSnapshot(), flight.getOriginTerminal())
                || !Objects.equals(visit.getDestinationTerminalSnapshot(), flight.getDestinationTerminal());
    }

    @Transactional
    public AircraftVisit acknowledge(UUID visitId) {
        String tenantId = TenantContext.get();
        AircraftVisit visit = aircraftVisitRepository.findByIdAndTenantId(visitId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Visit not found: " + visitId));
        FlightLeg flight = flightLegRepository.findByIdAndTenantId(visit.getFlightLegId(), tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Flight not found: " + visit.getFlightLegId()));
        visit.acknowledgeDrift(flight.getAircraftRegistration(), flight.getScheduledOnBlock(),
                flight.getOriginTerminal(), flight.getDestinationTerminal());
        UUID pairingId = findConfirmedPairingId(tenantId, visit.getFlightLegId());
        visit.setPairingId(pairingId);
        return visit;
    }
}
