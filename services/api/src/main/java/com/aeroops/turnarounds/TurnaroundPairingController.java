package com.aeroops.turnarounds;

import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tenant is always resolved from {@link TenantContext}, never from a request parameter —
 * same rule as every other controller in this codebase. The GET is unrestricted (read-only,
 * matching every other GET), the three mutating actions require the same mutating-role set
 * {@code hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')} already used by
 * {@code IncidentController}/{@code StandAssignmentController}/{@code TurnaroundController}.
 */
@RestController
public class TurnaroundPairingController {

    private final TurnaroundPairingRepository pairingRepository;
    private final TurnaroundPairingService pairingService;
    private final FlightLegRepository flightLegRepository;

    public TurnaroundPairingController(TurnaroundPairingRepository pairingRepository,
                                        TurnaroundPairingService pairingService,
                                        FlightLegRepository flightLegRepository) {
        this.pairingRepository = pairingRepository;
        this.pairingService = pairingService;
        this.flightLegRepository = flightLegRepository;
    }

    @GetMapping("/v1/turnaround-pairings")
    public List<TurnaroundPairingView> list(@RequestParam(name = "airport", required = false) String airportIcao) {
        String tenantId = TenantContext.get();
        List<TurnaroundPairing> pairings = airportIcao != null
                ? pairingRepository.findByTenantIdAndAirportIcaoOrderByCreatedAtDesc(tenantId, airportIcao)
                : pairingRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        return pairings.stream().map(this::toView).toList();
    }

    @PostMapping("/v1/turnaround-pairings/{id}/confirm")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public TurnaroundPairingView confirm(@PathVariable UUID id) {
        return toView(pairingService.confirm(id));
    }

    @PostMapping("/v1/turnaround-pairings/{id}/reject")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public TurnaroundPairingView reject(@PathVariable UUID id) {
        return toView(pairingService.reject(id));
    }

    @PostMapping("/v1/turnaround-pairings/{id}/unlink")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public TurnaroundPairingView unlink(@PathVariable UUID id) {
        return toView(pairingService.unlink(id));
    }

    private TurnaroundPairingView toView(TurnaroundPairing pairing) {
        String tenantId = TenantContext.get();
        Optional<FlightLeg> inbound = flightLegRepository.findByIdAndTenantId(pairing.getInboundFlightId(), tenantId);
        Optional<FlightLeg> outbound = flightLegRepository.findByIdAndTenantId(pairing.getOutboundFlightId(), tenantId);

        if (inbound.isEmpty() || outbound.isEmpty()) {
            return TurnaroundPairingView.from(pairing, null, "A paired flight record could no longer be found.");
        }

        var duration = pairingService.actualTurnaroundDuration(inbound.get(), outbound.get());
        String reason = null;
        if (duration == null) {
            if (inbound.get().getActualOnBlock() == null && outbound.get().getActualOffBlock() == null) {
                reason = "Needs confirmation — neither flight has a recorded actual time yet.";
            } else if (inbound.get().getActualOnBlock() == null) {
                reason = "Needs confirmation — inbound flight has no recorded actual on-block time yet.";
            } else {
                reason = "Needs confirmation — outbound flight has no recorded actual off-block time yet.";
            }
        }
        return TurnaroundPairingView.from(pairing, duration, reason);
    }
}
