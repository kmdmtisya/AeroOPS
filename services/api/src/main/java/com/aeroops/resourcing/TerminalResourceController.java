package com.aeroops.resourcing;

import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.TenantContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Terminal Resource Dashboard's single aggregate endpoint — batch-loads every open visit's
 * requirements/allocations/actuals for the terminal/date in bulk (one query per table,
 * grouped in memory), same convention as {@code RiskController.riskBatch()}, rather than one
 * HTTP call per visit.
 */
@RestController
@RequestMapping("/v1/terminals")
public class TerminalResourceController {

    private final FlightLegRepository flightLegRepository;
    private final AircraftVisitRepository aircraftVisitRepository;
    private final RequirementRepository requirementRepository;
    private final AllocationRepository allocationRepository;
    private final ActualDeploymentSegmentRepository actualDeploymentSegmentRepository;
    private final ResourceRepository resourceRepository;
    private final AircraftVisitService aircraftVisitService;

    public TerminalResourceController(FlightLegRepository flightLegRepository,
                                       AircraftVisitRepository aircraftVisitRepository,
                                       RequirementRepository requirementRepository,
                                       AllocationRepository allocationRepository,
                                       ActualDeploymentSegmentRepository actualDeploymentSegmentRepository,
                                       ResourceRepository resourceRepository,
                                       AircraftVisitService aircraftVisitService) {
        this.flightLegRepository = flightLegRepository;
        this.aircraftVisitRepository = aircraftVisitRepository;
        this.requirementRepository = requirementRepository;
        this.allocationRepository = allocationRepository;
        this.actualDeploymentSegmentRepository = actualDeploymentSegmentRepository;
        this.resourceRepository = resourceRepository;
        this.aircraftVisitService = aircraftVisitService;
    }

    @GetMapping("/{terminal}/resource-summary")
    public TerminalResourceSummaryView summary(@PathVariable String terminal, @RequestParam LocalDate date) {
        String tenantId = TenantContext.get();
        List<FlightLeg> dayFlights = flightLegRepository.findByTenantIdAndServiceDate(tenantId, date);
        List<FlightLeg> terminalFlights = dayFlights.stream()
                .filter(f -> terminal.equals(f.getOriginTerminal()) || terminal.equals(f.getDestinationTerminal()))
                .toList();

        List<UUID> flightLegIds = terminalFlights.stream().map(FlightLeg::getId).toList();
        List<AircraftVisit> visits = flightLegIds.isEmpty() ? List.of()
                : aircraftVisitRepository.findByTenantIdAndFlightLegIdIn(tenantId, flightLegIds);
        List<UUID> visitIds = visits.stream().map(AircraftVisit::getId).toList();

        List<Requirement> requirements = visitIds.isEmpty() ? List.of()
                : requirementRepository.findByTenantIdAndVisitIdIn(tenantId, visitIds);
        List<Allocation> allocations = visitIds.isEmpty() ? List.of()
                : allocationRepository.findByTenantIdAndVisitIdIn(tenantId, visitIds);
        List<UUID> allocationIds = allocations.stream().map(Allocation::getId).toList();
        List<ActualDeploymentSegment> actualSegments = allocationIds.isEmpty() ? List.of()
                : actualDeploymentSegmentRepository.findByTenantIdAndAllocationIdIn(tenantId, allocationIds);
        Map<UUID, Resource> resourcesById = resourceRepository.findAllById(
                        allocations.stream().map(Allocation::getResourceId).filter(java.util.Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Resource::getId, r -> r));

        Instant asOf = Instant.now();
        List<WorkAreaMetrics> byWorkArea = requirements.stream()
                .map(r -> Map.entry(r.getWorkAreaInstanceId(), r.getRoleOrType()))
                .distinct()
                .map(key -> AllocationMetricsService.summarizeWorkArea(
                        key.getKey(), key.getValue(), requirements, allocations, actualSegments, asOf))
                .toList();

        // Drill-down behind the dashboard's per-terminal work-area dropdown: for every
        // (visit, work area, role) combination actually present, the same required/
        // assigned/actual/shortfall numbers as byWorkArea above, but scoped to one visit's
        // own requirements/allocations rather than summed across the whole terminal —
        // kept at the same (visit, workAreaInstanceId, roleOrType) granularity as
        // WorkAreaMetrics, never summed across roles.
        Map<UUID, List<WorkAreaVisitEntry>> visitsByWorkArea = new LinkedHashMap<>();
        for (AircraftVisit visit : visits) {
            List<Requirement> visitRequirements = requirements.stream()
                    .filter(r -> r.getVisitId().equals(visit.getId()))
                    .toList();
            List<Allocation> visitAllocations = allocations.stream()
                    .filter(a -> a.getVisitId().equals(visit.getId()))
                    .toList();
            visitRequirements.stream()
                    .map(r -> Map.entry(r.getWorkAreaInstanceId(), r.getRoleOrType()))
                    .distinct()
                    .forEach(key -> {
                        WorkAreaMetrics m = AllocationMetricsService.summarizeWorkArea(
                                key.getKey(), key.getValue(), visitRequirements, visitAllocations, actualSegments, asOf);
                        visitsByWorkArea.computeIfAbsent(key.getKey(), k -> new ArrayList<>())
                                .add(new WorkAreaVisitEntry(key.getKey(), visit.getId(), visit.getFlightLegId(),
                                        key.getValue(), m.required(), m.assigned(), m.actual(), m.shortfall()));
                    });
        }

        Instant dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        List<HourlyDemandCapacityPoint> hourlySeries = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            Instant hourInstant = dayStart.plusSeconds(hour * 3600L);
            int required = 0;
            int assigned = 0;
            for (Map.Entry<UUID, String> key : requirements.stream()
                    .map(r -> Map.entry(r.getWorkAreaInstanceId(), r.getRoleOrType())).distinct().toList()) {
                WorkAreaMetrics m = AllocationMetricsService.summarizeWorkArea(
                        key.getKey(), key.getValue(), requirements, allocations, actualSegments, hourInstant);
                required += m.required();
                assigned += m.assigned();
            }
            hourlySeries.add(new HourlyDemandCapacityPoint(hourInstant, required, assigned));
        }

        List<RankedAtRiskVisit> atRisk = new ArrayList<>();
        for (AircraftVisit visit : visits) {
            FlightLeg flight = terminalFlights.stream().filter(f -> f.getId().equals(visit.getFlightLegId())).findFirst().orElse(null);
            boolean needsReview = flight != null && aircraftVisitService.needsImpactReview(visit, flight);
            List<Requirement> visitReqs = requirements.stream().filter(r -> r.getVisitId().equals(visit.getId())).toList();
            int totalShortfall = visitReqs.stream()
                    .map(r -> Map.entry(r.getWorkAreaInstanceId(), r.getRoleOrType())).distinct()
                    .mapToInt(key -> AllocationMetricsService.summarizeWorkArea(
                            key.getKey(), key.getValue(), requirements, allocations, actualSegments, asOf).shortfall())
                    .sum();
            if (totalShortfall > 0 || needsReview) {
                atRisk.add(new RankedAtRiskVisit(visit.getFlightLegId(), visit.getId(), totalShortfall, needsReview));
            }
        }
        atRisk.sort((a, b) -> Integer.compare(b.totalShortfall(), a.totalShortfall()));

        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                allocations, actualSegments, resourcesById, dayStart, dayStart.plusSeconds(86400), asOf);

        return new TerminalResourceSummaryView(terminal, date, asOf, byWorkArea, hourlySeries, atRisk,
                aggregate.namedEquipmentUnitsByType(), visitsByWorkArea);
    }
}
