package com.aeroops.resourcing;

import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.stands.StandAssignmentRepository;
import com.aeroops.stands.StandAssignmentView;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import com.aeroops.turnarounds.TurnaroundPairingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tenant always resolved from {@link TenantContext} — same rule as every other controller.
 * GET is ungated; action endpoints are gated per role, matching this codebase's existing
 * per-action convention (CONTROLLER/PLANNER/TENANT_ADMIN propose/approve/cancel; HANDLER
 * additionally allowed to accept/start/pause/resume/complete/record-actual, same widening
 * {@code TurnaroundController}'s task-complete endpoint already uses).
 */
@RestController
@RequestMapping("/v1/visits")
public class VisitResourceController {

    private final AircraftVisitService aircraftVisitService;
    private final VisitResourceService visitResourceService;
    private final AllocationService allocationService;
    private final FlightLegRepository flightLegRepository;
    private final RequirementRepository requirementRepository;
    private final AllocationRepository allocationRepository;
    private final ActualDeploymentSegmentRepository actualDeploymentSegmentRepository;
    private final ResourceRepository resourceRepository;
    private final StandAssignmentRepository standAssignmentRepository;
    private final TurnaroundPairingRepository turnaroundPairingRepository;

    public VisitResourceController(AircraftVisitService aircraftVisitService,
                                    VisitResourceService visitResourceService,
                                    AllocationService allocationService,
                                    FlightLegRepository flightLegRepository,
                                    RequirementRepository requirementRepository,
                                    AllocationRepository allocationRepository,
                                    ActualDeploymentSegmentRepository actualDeploymentSegmentRepository,
                                    ResourceRepository resourceRepository,
                                    StandAssignmentRepository standAssignmentRepository,
                                    TurnaroundPairingRepository turnaroundPairingRepository) {
        this.aircraftVisitService = aircraftVisitService;
        this.visitResourceService = visitResourceService;
        this.allocationService = allocationService;
        this.flightLegRepository = flightLegRepository;
        this.requirementRepository = requirementRepository;
        this.allocationRepository = allocationRepository;
        this.actualDeploymentSegmentRepository = actualDeploymentSegmentRepository;
        this.resourceRepository = resourceRepository;
        this.standAssignmentRepository = standAssignmentRepository;
        this.turnaroundPairingRepository = turnaroundPairingRepository;
    }

    @GetMapping("/{flightLegId}/resources")
    public VisitResourceView view(@PathVariable UUID flightLegId) {
        String tenantId = TenantContext.get();
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);
        FlightLeg flight = flightLegRepository.findByIdAndTenantId(flightLegId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Flight not found: " + flightLegId));
        boolean needsImpactReview = aircraftVisitService.needsImpactReview(visit, flight);

        List<UUID> legIdsForStandHistory = new ArrayList<>(List.of(flightLegId));
        if (visit.getPairingId() != null) {
            turnaroundPairingRepository.findByIdAndTenantId(visit.getPairingId(), tenantId).ifPresent(pairing -> {
                legIdsForStandHistory.add(pairing.getInboundFlightId());
                legIdsForStandHistory.add(pairing.getOutboundFlightId());
            });
        }
        List<StandAssignmentView> standHistory = legIdsForStandHistory.stream().distinct()
                .flatMap(legId -> standAssignmentRepository.findByFlightIdAndTenantIdOrderByWindowStartAsc(legId, tenantId).stream())
                .map(StandAssignmentView::from)
                .sorted((a, b) -> a.windowStart().compareTo(b.windowStart()))
                .toList();

        List<Requirement> requirements = requirementRepository.findByTenantIdAndVisitId(tenantId, visit.getId());
        List<Allocation> allocations = allocationRepository.findByTenantIdAndVisitId(tenantId, visit.getId());
        List<ActualDeploymentSegment> actualSegments = actualDeploymentSegmentRepository.findByTenantIdAndAllocationIdIn(
                tenantId, allocations.stream().map(Allocation::getId).toList());

        Map<UUID, Requirement> requirementsById = requirements.stream()
                .collect(Collectors.toMap(Requirement::getId, r -> r));
        Map<UUID, Resource> resourcesById = resourceRepository.findAllById(
                        allocations.stream().map(Allocation::getResourceId).filter(java.util.Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Resource::getId, r -> r));

        Instant asOf = Instant.now();
        List<WorkAreaMetrics> metricsByWorkArea = requirements.stream()
                .map(r -> Map.entry(r.getWorkAreaInstanceId(), r.getRoleOrType()))
                .distinct()
                .map(key -> AllocationMetricsService.summarizeWorkArea(
                        key.getKey(), key.getValue(), requirements, allocations, actualSegments, asOf))
                .toList();

        // The reporting window must cover allocations too, not just requirements — an
        // ad-hoc allocation (no requirement, e.g. proposed directly against a work area) has
        // no requirement row to derive a window from, and would otherwise be invisible to
        // the aggregate even though it has real actual-deployment evidence.
        List<Instant> windowStarts = new ArrayList<>();
        List<Instant> windowEnds = new ArrayList<>();
        requirements.forEach(r -> { windowStarts.add(r.getWindowStart()); windowEnds.add(r.getWindowEnd()); });
        allocations.forEach(a -> { windowStarts.add(a.getWindowStart()); windowEnds.add(a.getWindowEnd()); });
        Instant windowStart = windowStarts.stream().min(Instant::compareTo).orElse(asOf);
        Instant windowEnd = windowEnds.stream().max(Instant::compareTo).orElse(asOf);
        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                allocations, actualSegments, resourcesById, windowStart, windowEnd, asOf);

        List<AllocationView> allocationViews = allocations.stream()
                .map(a -> AllocationView.from(a,
                        a.getRequirementId() != null && requirementsById.containsKey(a.getRequirementId())
                                ? requirementsById.get(a.getRequirementId()).getRoleOrType() : null,
                        a.getResourceId() != null && resourcesById.containsKey(a.getResourceId())
                                ? resourcesById.get(a.getResourceId()).getDisplayName() : null))
                .toList();

        return new VisitResourceView(visit.getId(), flightLegId, visit.getPairingId(),
                visit.getAircraftRegistrationSnapshot(), visit.getLifecycle(), needsImpactReview, standHistory,
                requirements.stream().map(RequirementView::from).toList(), allocationViews,
                actualSegments.stream().map(ActualDeploymentSegmentView::from).toList(),
                metricsByWorkArea, aggregate, asOf);
    }

    @PostMapping("/{flightLegId}/acknowledge")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public Map<String, Object> acknowledge(@PathVariable UUID flightLegId) {
        String tenantId = TenantContext.get();
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);
        aircraftVisitService.acknowledge(visit.getId());
        return Map.of("acknowledged", true);
    }

    @PostMapping("/{flightLegId}/requirements/generate")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public GenerateRequirementsResult generateRequirements(@PathVariable UUID flightLegId,
                                                             @RequestParam String aircraftCategory,
                                                             @RequestParam String serviceType) {
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);
        return visitResourceService.generateRequirements(visit.getId(), aircraftCategory, serviceType);
    }

    @PostMapping("/{flightLegId}/allocations")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public ResponseEntity<?> propose(@PathVariable UUID flightLegId, @RequestBody ProposeAllocationRequest request) {
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);
        AllocationResult result = allocationService.propose(visit.getId(), request);
        if (result.conflict()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "reason", result.conflictReason(),
                    "conflicting", result.conflicting().stream().map(a -> AllocationView.from(a, null, null)).toList()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(AllocationView.from(result.allocation(), null, null));
    }

    @PostMapping("/allocations/{id}/approve")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView approve(@PathVariable UUID id) {
        return AllocationView.from(allocationService.approve(id, ActorContext.get()), null, null);
    }

    @PostMapping("/allocations/{id}/accept")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView accept(@PathVariable UUID id) {
        return AllocationView.from(allocationService.accept(id), null, null);
    }

    @PostMapping("/allocations/{id}/start")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView start(@PathVariable UUID id) {
        return AllocationView.from(allocationService.start(id), null, null);
    }

    @PostMapping("/allocations/{id}/pause")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView pause(@PathVariable UUID id) {
        return AllocationView.from(allocationService.pause(id), null, null);
    }

    @PostMapping("/allocations/{id}/resume")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView resume(@PathVariable UUID id) {
        return AllocationView.from(allocationService.resume(id), null, null);
    }

    @PostMapping("/allocations/{id}/complete")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView complete(@PathVariable UUID id) {
        return AllocationView.from(allocationService.complete(id), null, null);
    }

    @PostMapping("/allocations/{id}/cancel")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView cancel(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        return AllocationView.from(allocationService.cancel(id, body.get("reason")), null, null);
    }

    @PostMapping("/allocations/{id}/no-show")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public AllocationView noShow(@PathVariable UUID id) {
        return AllocationView.from(allocationService.noShow(id), null, null);
    }

    @PostMapping("/allocations/{id}/actual-segments")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public ResponseEntity<ActualDeploymentSegmentView> recordActual(@PathVariable UUID id,
                                                                      @RequestBody RecordActualSegmentRequest request) {
        ActualDeploymentSegment segment = allocationService.recordActualSegment(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ActualDeploymentSegmentView.from(segment));
    }
}
