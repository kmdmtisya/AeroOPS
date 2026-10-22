package com.aeroops.stands;

import com.aeroops.tenancy.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class StandAssignmentController {

    private final StandAssignmentService standAssignmentService;
    private final StandRepository standRepository;
    private final StandAssignmentRepository standAssignmentRepository;

    public StandAssignmentController(StandAssignmentService standAssignmentService,
                                      StandRepository standRepository,
                                      StandAssignmentRepository standAssignmentRepository) {
        this.standAssignmentService = standAssignmentService;
        this.standRepository = standRepository;
        this.standAssignmentRepository = standAssignmentRepository;
    }

    @GetMapping("/v1/stands")
    public List<StandView> list() {
        String tenantId = TenantContext.get();
        return standRepository.findByTenantId(tenantId).stream()
                .map(StandView::from)
                .toList();
    }

    @GetMapping("/v1/stands/{id}/assignments")
    public List<StandAssignmentView> assignmentsForStand(@PathVariable UUID id) {
        String tenantId = TenantContext.get();
        standRepository.findById(id)
                .filter(stand -> stand.getTenantId().equals(tenantId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stand not found: " + id));
        return standAssignmentRepository.findByStandIdAndTenantIdOrderByWindowStartAsc(id, tenantId).stream()
                .map(StandAssignmentView::from)
                .toList();
    }

    @PostMapping("/v1/stand-assignments")
    @PreAuthorize("hasAnyRole('CONTROLLER', 'PLANNER', 'TENANT_ADMIN')")
    public ResponseEntity<?> assign(@RequestBody AssignStandRequest request) {
        StandAssignmentResult result = standAssignmentService.assign(request);
        if (result.conflict()) {
            List<StandAssignmentView> conflicting = result.conflicting().stream()
                    .map(StandAssignmentView::from)
                    .toList();
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("conflicting", conflicting));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(StandAssignmentView.from(result.assignment()));
    }

    @GetMapping("/v1/stands/board")
    public List<StandAssignmentView> board(@RequestParam("date") LocalDate date) {
        return standAssignmentService.board(date).stream()
                .map(StandAssignmentView::from)
                .toList();
    }

    @GetMapping("/v1/flights/{id}/stand-assignments")
    public List<StandAssignmentView> assignmentsForFlight(@PathVariable("id") UUID flightLegId) {
        String tenantId = TenantContext.get();
        return standAssignmentRepository.findByFlightIdAndTenantIdOrderByWindowStartAsc(flightLegId, tenantId).stream()
                .map(StandAssignmentView::from)
                .toList();
    }
}
