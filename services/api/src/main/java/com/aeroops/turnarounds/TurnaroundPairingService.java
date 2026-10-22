package com.aeroops.turnarounds;

import com.aeroops.audit.AuditEvent;
import com.aeroops.audit.AuditEventRepository;
import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Proposes, confirms, rejects and unlinks inbound/outbound flight pairings by aircraft
 * registration — a genuinely new domain concept, no prior precedent in this codebase (see
 * docs/AEROOPS_EXECUTION_PLAN_PHASE7.md). Pairing rules, verbatim from the request:
 * matching aircraft registration, matching turnaround airport, valid chronological
 * sequence, no conflicting confirmed pairing, a configurable maximum interval between
 * flights. Follows the same "proposal, never automatic" convention already established by
 * {@code com.aeroops.stands.StandAssignmentService} — this service only ever creates
 * {@code PROPOSED} rows; a human (via the role-gated controller) confirms, rejects, or
 * unlinks.
 */
@Service
public class TurnaroundPairingService {

    private static final Logger log = LoggerFactory.getLogger(TurnaroundPairingService.class);

    private final TurnaroundPairingRepository pairingRepository;
    private final FlightLegRepository flightLegRepository;
    private final TurnaroundRepository turnaroundRepository;
    private final TurnaroundService turnaroundService;
    private final AuditEventRepository auditEventRepository;

    public TurnaroundPairingService(TurnaroundPairingRepository pairingRepository,
                                     FlightLegRepository flightLegRepository,
                                     TurnaroundRepository turnaroundRepository,
                                     TurnaroundService turnaroundService,
                                     AuditEventRepository auditEventRepository) {
        this.pairingRepository = pairingRepository;
        this.flightLegRepository = flightLegRepository;
        this.turnaroundRepository = turnaroundRepository;
        this.turnaroundService = turnaroundService;
        this.auditEventRepository = auditEventRepository;
    }

    /**
     * Scans every known aircraft registration for this tenant and proposes a pairing for
     * any inbound/outbound flight combination at {@code airportIcao} that satisfies every
     * rule and doesn't already have a {@code PROPOSED}/{@code CONFIRMED} pairing between
     * that exact pair. Called after every FlightAware sync batch (see
     * {@code FlightAwareFeedScheduler}), not on a separate schedule of its own — pairing
     * candidates only change when new flight data arrives.
     *
     * <p>Also rejects any still-{@code PROPOSED} pairing whose aircraft registration no
     * longer matches current flight data on either side (an aircraft substitution) —
     * per the request's "handle aircraft changes without retaining an invalid pairing."
     * A {@code CONFIRMED} pairing is never auto-rejected this way; only a human unlink
     * can undo a confirmation.
     */
    @Transactional
    public void proposePairingsForAirport(String airportIcao, int maxTurnaroundIntervalMinutes) {
        String tenantId = TenantContext.get();

        rejectStaleProposedPairings(tenantId);

        List<String> registrations = flightLegRepository.findDistinctAircraftRegistrationsByTenantId(tenantId);
        int proposed = 0;
        for (String registration : registrations) {
            proposed += proposePairingForAircraft(tenantId, registration, airportIcao, maxTurnaroundIntervalMinutes);
        }
        if (proposed > 0) {
            log.info("Turnaround pairing pass for {}: proposed {} new pairing(s) across {} known registration(s)",
                    airportIcao, proposed, registrations.size());
        }
    }

    private int proposePairingForAircraft(String tenantId, String registration, String airportIcao,
                                           int maxTurnaroundIntervalMinutes) {
        List<FlightLeg> flightsForAircraft = flightLegRepository
                .findByTenantIdAndAircraftRegistration(tenantId, registration);

        Set<UUID> alreadyPairedInbound = pairingRepository.findByTenantIdAndStatus(tenantId, TurnaroundPairing.STATUS_CONFIRMED)
                .stream().map(TurnaroundPairing::getInboundFlightId).collect(Collectors.toSet());
        Set<UUID> alreadyPairedOutbound = pairingRepository.findByTenantIdAndStatus(tenantId, TurnaroundPairing.STATUS_CONFIRMED)
                .stream().map(TurnaroundPairing::getOutboundFlightId).collect(Collectors.toSet());

        List<FlightLeg> inboundCandidates = flightsForAircraft.stream()
                .filter(f -> airportIcao.equalsIgnoreCase(f.getDestination()))
                .filter(f -> f.getActualOnBlock() != null || f.getEstimatedOnBlock() != null || f.getScheduledOnBlock() != null)
                .filter(f -> !alreadyPairedInbound.contains(f.getId()))
                .sorted(Comparator.comparing(TurnaroundPairingService::effectiveInTime))
                .toList();

        List<FlightLeg> outboundCandidates = flightsForAircraft.stream()
                .filter(f -> airportIcao.equalsIgnoreCase(f.getOrigin()))
                .filter(f -> f.getActualOffBlock() != null || f.getEstimatedOffBlock() != null || f.getScheduledOffBlock() != null)
                .filter(f -> !alreadyPairedOutbound.contains(f.getId()))
                .sorted(Comparator.comparing(TurnaroundPairingService::effectiveOutTime))
                .toList();

        int proposedCount = 0;
        for (FlightLeg inbound : inboundCandidates) {
            Instant inTime = effectiveInTime(inbound);
            Optional<FlightLeg> match = outboundCandidates.stream()
                    .filter(outbound -> !outbound.getId().equals(inbound.getId()))
                    .filter(outbound -> effectiveOutTime(outbound).isAfter(inTime))
                    .filter(outbound -> Duration.between(inTime, effectiveOutTime(outbound))
                            .toMinutes() <= maxTurnaroundIntervalMinutes)
                    .min(Comparator.comparing(TurnaroundPairingService::effectiveOutTime));

            if (match.isEmpty()) continue;
            FlightLeg outbound = match.get();

            if (pairingRepository.findByTenantIdAndInboundFlightIdAndOutboundFlightId(
                    tenantId, inbound.getId(), outbound.getId()).isPresent()) {
                continue;
            }

            TurnaroundPairing pairing = TurnaroundPairing.propose(
                    tenantId, inbound.getId(), outbound.getId(), registration, airportIcao);
            pairingRepository.save(pairing);
            proposedCount++;
        }
        return proposedCount;
    }

    private void rejectStaleProposedPairings(String tenantId) {
        for (TurnaroundPairing pairing : pairingRepository.findByTenantIdAndStatus(tenantId, TurnaroundPairing.STATUS_PROPOSED)) {
            Optional<FlightLeg> inbound = flightLegRepository.findByIdAndTenantId(pairing.getInboundFlightId(), tenantId);
            Optional<FlightLeg> outbound = flightLegRepository.findByIdAndTenantId(pairing.getOutboundFlightId(), tenantId);

            boolean stillMatches = inbound.isPresent() && outbound.isPresent()
                    && pairing.getAircraftRegistration().equals(inbound.get().getAircraftRegistration())
                    && pairing.getAircraftRegistration().equals(outbound.get().getAircraftRegistration());

            if (!stillMatches) {
                pairing.reject();
                log.info("Rejected stale pairing {} — aircraft registration no longer matches on both flights " +
                        "(substitution or data correction)", pairing.getId());
            }
        }
    }

    @Transactional
    public TurnaroundPairing confirm(UUID pairingId) {
        String tenantId = TenantContext.get();
        TurnaroundPairing pairing = pairingRepository.findByIdAndTenantId(pairingId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pairing not found: " + pairingId));

        pairing.confirm(ActorContext.get(), Instant.now());

        // createForFlight is idempotent (see TurnaroundService) — confirming the same
        // pairing twice (e.g. a stale UI retry) never duplicates the task shell.
        Turnaround turnaround = turnaroundService.createForFlight(pairing.getInboundFlightId());
        if (turnaround.getPairingId() == null) {
            turnaround.setPairingId(pairing.getId());
            turnaroundRepository.save(turnaround);
        }

        audit(tenantId, "TURNAROUND_PAIRING_CONFIRMED", pairing.getId(),
                TurnaroundPairing.STATUS_PROPOSED, TurnaroundPairing.STATUS_CONFIRMED);
        return pairing;
    }

    @Transactional
    public TurnaroundPairing reject(UUID pairingId) {
        String tenantId = TenantContext.get();
        TurnaroundPairing pairing = pairingRepository.findByIdAndTenantId(pairingId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pairing not found: " + pairingId));
        String before = pairing.getStatus();
        pairing.reject();
        audit(tenantId, "TURNAROUND_PAIRING_REJECTED", pairing.getId(), before, TurnaroundPairing.STATUS_REJECTED);
        return pairing;
    }

    @Transactional
    public TurnaroundPairing unlink(UUID pairingId) {
        String tenantId = TenantContext.get();
        TurnaroundPairing pairing = pairingRepository.findByIdAndTenantId(pairingId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pairing not found: " + pairingId));
        String before = pairing.getStatus();
        pairing.unlink();
        audit(tenantId, "TURNAROUND_PAIRING_UNLINKED", pairing.getId(), before, TurnaroundPairing.STATUS_UNLINKED);
        return pairing;
    }

    /**
     * Actual turnaround duration — computed only when both actual timestamps exist, per
     * the request's exact formula: outbound actual OUT (off-block) minus inbound actual IN
     * (on-block). Deliberately reuses the pre-existing on_block/off_block columns, not the
     * new OFF/ON (takeoff/landing) fields — those answer a different question (airborne
     * time, not ground time). Returns null (not a fabricated duration) when either side is
     * missing; the caller is responsible for rendering "Unavailable"/"Needs confirmation"
     * with the specific missing piece named.
     */
    public Duration actualTurnaroundDuration(FlightLeg inbound, FlightLeg outbound) {
        if (inbound.getActualOnBlock() == null || outbound.getActualOffBlock() == null) {
            return null;
        }
        return Duration.between(inbound.getActualOnBlock(), outbound.getActualOffBlock());
    }

    private static Instant effectiveInTime(FlightLeg flight) {
        if (flight.getActualOnBlock() != null) return flight.getActualOnBlock();
        if (flight.getEstimatedOnBlock() != null) return flight.getEstimatedOnBlock();
        return flight.getScheduledOnBlock();
    }

    private static Instant effectiveOutTime(FlightLeg flight) {
        if (flight.getActualOffBlock() != null) return flight.getActualOffBlock();
        if (flight.getEstimatedOffBlock() != null) return flight.getEstimatedOffBlock();
        return flight.getScheduledOffBlock();
    }

    private void audit(String tenantId, String action, UUID targetId, String beforeRef, String afterRef) {
        auditEventRepository.save(new AuditEvent(
                UUID.randomUUID(), tenantId, ActorContext.get(), action, "turnaround_pairing:" + targetId,
                beforeRef, afterRef, null, Instant.now()));
    }
}
