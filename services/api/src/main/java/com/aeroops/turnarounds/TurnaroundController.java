package com.aeroops.turnarounds;

import com.aeroops.tenancy.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
public class TurnaroundController {

    private final TurnaroundService turnaroundService;
    private final TurnaroundRepository turnaroundRepository;
    private final TaskRepository taskRepository;
    private final TaskRevisionRepository taskRevisionRepository;

    public TurnaroundController(TurnaroundService turnaroundService, TurnaroundRepository turnaroundRepository,
                                 TaskRepository taskRepository, TaskRevisionRepository taskRevisionRepository) {
        this.turnaroundService = turnaroundService;
        this.turnaroundRepository = turnaroundRepository;
        this.taskRepository = taskRepository;
        this.taskRevisionRepository = taskRevisionRepository;
    }

    @PostMapping("/v1/flights/{id}/turnarounds")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public ResponseEntity<TurnaroundView> create(@PathVariable("id") UUID flightLegId) {
        Turnaround turnaround = turnaroundService.createForFlight(flightLegId);
        return ResponseEntity.status(HttpStatus.CREATED).body(toView(turnaround));
    }

    @GetMapping("/v1/flights/{id}/turnarounds")
    public ResponseEntity<TurnaroundView> getForFlight(@PathVariable("id") UUID flightLegId) {
        return turnaroundRepository.findByFlightIdAndTenantId(flightLegId, TenantContext.get())
                .map(turnaround -> ResponseEntity.ok(toView(turnaround)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/v1/turnarounds/{id}/tasks/{taskId}/complete")
    @PreAuthorize("hasAnyRole('HANDLER', 'CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public TurnaroundView complete(@PathVariable("id") UUID turnaroundId, @PathVariable UUID taskId,
                                    @RequestBody CompleteTaskRequest request) {
        turnaroundService.completeTask(turnaroundId, taskId, request.actualAt());
        Turnaround turnaround = turnaroundRepository.findByIdAndTenantId(turnaroundId, TenantContext.get())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Turnaround not found: " + turnaroundId));
        return toView(turnaround);
    }

    /**
     * Batch counterpart to {@link #getForFlight(UUID)} — loads matching turnarounds, their
     * tasks and task revisions each in one bulk query (grouped in memory), instead of the
     * per-flight fan-out the frontend used to issue for every visible flight (see
     * docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7's "Known consequence" note). A flight
     * with no turnaround is simply absent from the result map (same "404 means none" meaning
     * as the single-flight endpoint, just without an actual per-flight 404). With no
     * {@code flightIds} given, loads every turnaround in the tenant — same convention as
     * {@code RiskController.riskBatch} and {@code FlightOpsMetricsService}'s own
     * full-tenant-load default (an explicit empty list, as opposed to an omitted param,
     * still short-circuits to empty — a caller that genuinely has zero flights should not
     * receive every other flight's turnaround back).
     */
    @GetMapping("/v1/turnarounds")
    public ResponseEntity<Map<UUID, TurnaroundView>> batchByFlight(
            @RequestParam(required = false) List<UUID> flightIds) {
        if (flightIds != null && flightIds.isEmpty()) {
            return ResponseEntity.ok(Map.of());
        }
        String tenantId = TenantContext.get();
        List<Turnaround> turnarounds = (flightIds == null)
                ? turnaroundRepository.findByTenantId(tenantId)
                : turnaroundRepository.findByFlightIdInAndTenantId(flightIds, tenantId);
        if (turnarounds.isEmpty()) {
            return ResponseEntity.ok(Map.of());
        }

        List<UUID> turnaroundIds = turnarounds.stream().map(Turnaround::getId).toList();
        Map<UUID, List<Task>> tasksByTurnaroundId = taskRepository
                .findByTurnaroundIdInAndTenantIdOrderBySequenceAsc(turnaroundIds, tenantId).stream()
                .collect(Collectors.groupingBy(Task::getTurnaroundId));

        List<UUID> taskIds = tasksByTurnaroundId.values().stream().flatMap(List::stream).map(Task::getId).toList();
        Map<UUID, List<TaskRevision>> revisionsByTaskId = taskIds.isEmpty() ? Map.of()
                : taskRevisionRepository.findByTaskIdInAndTenantIdOrderByRecordedAtAsc(taskIds, tenantId).stream()
                        .collect(Collectors.groupingBy(TaskRevision::getTaskId));

        Map<UUID, TurnaroundView> result = new LinkedHashMap<>();
        for (Turnaround turnaround : turnarounds) {
            List<TaskView> taskViews = tasksByTurnaroundId.getOrDefault(turnaround.getId(), List.of()).stream()
                    .map(task -> TaskView.from(task, revisionsByTaskId.getOrDefault(task.getId(), List.of())))
                    .toList();
            result.put(turnaround.getFlightId(), TurnaroundView.from(turnaround, taskViews));
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/v1/turnarounds/{id}")
    public TurnaroundView get(@PathVariable UUID id) {
        Turnaround turnaround = turnaroundRepository.findByIdAndTenantId(id, TenantContext.get())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Turnaround not found: " + id));
        return toView(turnaround);
    }

    private TurnaroundView toView(Turnaround turnaround) {
        String tenantId = TenantContext.get();
        List<TaskView> taskViews = taskRepository
                .findByTurnaroundIdAndTenantIdOrderBySequenceAsc(turnaround.getId(), tenantId).stream()
                .map(task -> TaskView.from(task,
                        taskRevisionRepository.findByTaskIdAndTenantIdOrderByRecordedAtAsc(task.getId(), tenantId)))
                .toList();
        return TurnaroundView.from(turnaround, taskViews);
    }
}
