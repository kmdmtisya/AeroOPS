package com.aeroops.risk;

import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.incidents.Incident;
import com.aeroops.incidents.IncidentRepository;
import com.aeroops.stands.StandAssignment;
import com.aeroops.stands.StandAssignmentRepository;
import com.aeroops.tenancy.TenantContext;
import com.aeroops.turnarounds.Task;
import com.aeroops.turnarounds.TaskRepository;
import com.aeroops.turnarounds.Turnaround;
import com.aeroops.turnarounds.TurnaroundRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Read-only rule-based delay-risk endpoint (roadmap Phase 5, F08). Tenant is always resolved
 * from {@link TenantContext}, never a request parameter or path segment — same rule as
 * {@link com.aeroops.flights.FlightController}. No @PreAuthorize restriction: read-only,
 * same as the other GET endpoints in this codebase.
 *
 * <p>Deliberately no class-level {@code @RequestMapping}: this class's two endpoints don't
 * share one path prefix ({@code /v1/flights/{id}/risk} vs {@code /v1/risk}), and Spring MVC
 * always concatenates a class-level prefix onto every method path regardless of whether the
 * method path itself starts with "/" — a class-level {@code @RequestMapping("/v1/flights")}
 * previously silently mapped the batch endpoint to {@code /v1/flights/v1/risk} instead of
 * {@code /v1/risk}, which no test ever exercised and the frontend's {@code fetchRiskBatch}
 * never actually reached (found live, once a larger flight count made the frontend fall
 * back to calling the bare endpoint directly). Every method below now states its own full
 * path instead, matching the convention most other controllers in this codebase already use
 * (e.g. {@code StandAssignmentController}, {@code TurnaroundController}).
 */
@RestController
public class RiskController {

    private final FlightLegRepository flightLegRepository;
    private final TurnaroundRepository turnaroundRepository;
    private final TaskRepository taskRepository;
    private final IncidentRepository incidentRepository;
    private final StandAssignmentRepository standAssignmentRepository;
    private final RiskScorer riskScorer;

    public RiskController(FlightLegRepository flightLegRepository,
                           TurnaroundRepository turnaroundRepository,
                           TaskRepository taskRepository,
                           IncidentRepository incidentRepository,
                           StandAssignmentRepository standAssignmentRepository,
                           RiskThresholdsProperties riskThresholdsProperties) {
        this.flightLegRepository = flightLegRepository;
        this.turnaroundRepository = turnaroundRepository;
        this.taskRepository = taskRepository;
        this.incidentRepository = incidentRepository;
        this.standAssignmentRepository = standAssignmentRepository;
        this.riskScorer = new RiskScorer(riskThresholdsProperties);
    }

    @GetMapping("/v1/flights/{id}/risk")
    public ResponseEntity<RiskView> risk(@PathVariable UUID id) {
        String tenantId = TenantContext.get();
        Optional<FlightLeg> flight = flightLegRepository.findByIdAndTenantId(id, tenantId);
        if (flight.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        List<Task> tasks = turnaroundRepository.findByFlightIdAndTenantId(id, tenantId)
                .map(Turnaround::getId)
                .map(turnaroundId -> taskRepository.findByTurnaroundIdAndTenantIdOrderBySequenceAsc(turnaroundId, tenantId))
                .orElseGet(List::of);

        List<Incident> incidents = incidentRepository.findByFlightLegIdAndTenantId(id, tenantId);

        StandAssignment standAssignment = standAssignmentRepository
                .findByFlightIdAndTenantIdAndStatus(id, tenantId, StandAssignment.STATUS_ACTIVE)
                .orElse(null);

        RiskAssessment assessment = riskScorer.assess(flight.get(), tasks, incidents, standAssignment, Instant.now());
        return ResponseEntity.ok(RiskView.from(assessment));
    }

    /**
     * Batch counterpart to {@link #risk(UUID)} — loads every flight's turnarounds/tasks/
     * incidents/active stand assignment in bulk (one query each, grouped in memory) rather
     * than the per-flight fan-out the frontend used to issue (one HTTP call per visible
     * flight; see docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7's "Known consequence" note).
     * With no {@code flightIds} given, scores every flight in the tenant, mirroring
     * {@link com.aeroops.flightops.FlightOpsMetricsService}'s own full-tenant-load convention.
     */
    @GetMapping("/v1/risk")
    public ResponseEntity<Map<UUID, RiskView>> riskBatch(@RequestParam(required = false) List<UUID> flightIds) {
        String tenantId = TenantContext.get();
        List<FlightLeg> flights = (flightIds == null || flightIds.isEmpty())
                ? flightLegRepository.findByTenantId(tenantId)
                : flightLegRepository.findByIdInAndTenantId(flightIds, tenantId);
        if (flights.isEmpty()) {
            return ResponseEntity.ok(Map.of());
        }
        List<UUID> ids = flights.stream().map(FlightLeg::getId).toList();

        Map<UUID, Turnaround> turnaroundByFlightId = turnaroundRepository.findByFlightIdInAndTenantId(ids, tenantId)
                .stream().collect(Collectors.toMap(Turnaround::getFlightId, t -> t));

        List<UUID> turnaroundIds = turnaroundByFlightId.values().stream().map(Turnaround::getId).toList();
        Map<UUID, List<Task>> tasksByTurnaroundId = turnaroundIds.isEmpty() ? Map.of()
                : taskRepository.findByTurnaroundIdInAndTenantIdOrderBySequenceAsc(turnaroundIds, tenantId).stream()
                        .collect(Collectors.groupingBy(Task::getTurnaroundId));

        Map<UUID, List<Incident>> incidentsByFlightId = incidentRepository.findByFlightLegIdInAndTenantId(ids, tenantId)
                .stream().collect(Collectors.groupingBy(Incident::getFlightLegId));

        Map<UUID, StandAssignment> activeStandByFlightId = standAssignmentRepository
                .findByFlightIdInAndTenantIdAndStatus(ids, tenantId, StandAssignment.STATUS_ACTIVE).stream()
                .collect(Collectors.toMap(StandAssignment::getFlightId, s -> s));

        Instant now = Instant.now();
        Map<UUID, RiskView> result = new LinkedHashMap<>();
        for (FlightLeg flight : flights) {
            Turnaround turnaround = turnaroundByFlightId.get(flight.getId());
            List<Task> tasks = turnaround == null ? List.of()
                    : tasksByTurnaroundId.getOrDefault(turnaround.getId(), List.of());
            List<Incident> incidents = incidentsByFlightId.getOrDefault(flight.getId(), List.of());
            StandAssignment standAssignment = activeStandByFlightId.get(flight.getId());
            RiskAssessment assessment = riskScorer.assess(flight, tasks, incidents, standAssignment, now);
            result.put(flight.getId(), RiskView.from(assessment));
        }
        return ResponseEntity.ok(result);
    }
}
