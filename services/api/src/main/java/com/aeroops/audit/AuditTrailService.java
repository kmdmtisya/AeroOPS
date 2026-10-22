package com.aeroops.audit;

import com.aeroops.incidents.IncidentRepository;
import com.aeroops.stands.StandAssignmentRepository;
import com.aeroops.turnarounds.TurnaroundRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Assembles a flight's audit history by resolving every target key written against it
 * (incident:*, turnaround:*, stand_assignment:*) — see IncidentService/TurnaroundService/
 * StandAssignmentService's own audit() helpers for the "{type}:{id}" target convention.
 * Read-only; writes nothing.
 */
@Service
public class AuditTrailService {

    private final AuditEventRepository auditEventRepository;
    private final IncidentRepository incidentRepository;
    private final TurnaroundRepository turnaroundRepository;
    private final StandAssignmentRepository standAssignmentRepository;

    public AuditTrailService(AuditEventRepository auditEventRepository,
                              IncidentRepository incidentRepository,
                              TurnaroundRepository turnaroundRepository,
                              StandAssignmentRepository standAssignmentRepository) {
        this.auditEventRepository = auditEventRepository;
        this.incidentRepository = incidentRepository;
        this.turnaroundRepository = turnaroundRepository;
        this.standAssignmentRepository = standAssignmentRepository;
    }

    public List<AuditEventView> forFlight(UUID flightLegId, String tenantId) {
        List<String> targets = new ArrayList<>();

        incidentRepository.findByFlightLegIdAndTenantId(flightLegId, tenantId)
                .forEach(incident -> targets.add("incident:" + incident.getId()));

        turnaroundRepository.findByFlightIdAndTenantId(flightLegId, tenantId)
                .ifPresent(turnaround -> targets.add("turnaround:" + turnaround.getId()));

        standAssignmentRepository.findByFlightIdAndTenantIdOrderByWindowStartAsc(flightLegId, tenantId)
                .forEach(assignment -> targets.add("stand_assignment:" + assignment.getId()));

        if (targets.isEmpty()) {
            return List.of();
        }

        return auditEventRepository.findByTenantIdAndTargetInOrderByOccurredAtAsc(tenantId, targets).stream()
                .map(AuditEventView::from)
                .toList();
    }
}
