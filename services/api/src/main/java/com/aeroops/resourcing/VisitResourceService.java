package com.aeroops.resourcing;

import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.TenantContext;
import com.aeroops.workarea.WorkAreaInstance;
import com.aeroops.workarea.WorkAreaInstanceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Orchestrates one visit's requirement generation — the get-or-create visit lookup and
 * allocation CRUD live in {@link AircraftVisitService}/{@link AllocationService}; this class
 * is specifically the "generate requirements from a template" step (spec §5 step 3), kept
 * separate because it is the one place a reasonable person could mistake a demo fixture for
 * a real staffing standard if it weren't clearly isolated and labelled.
 */
@Service
public class VisitResourceService {

    private final RequirementTemplateRepository requirementTemplateRepository;
    private final RequirementRepository requirementRepository;
    private final WorkAreaInstanceRepository workAreaInstanceRepository;
    private final FlightLegRepository flightLegRepository;
    private final AircraftVisitRepository aircraftVisitRepository;

    public VisitResourceService(RequirementTemplateRepository requirementTemplateRepository,
                                 RequirementRepository requirementRepository,
                                 WorkAreaInstanceRepository workAreaInstanceRepository,
                                 FlightLegRepository flightLegRepository,
                                 AircraftVisitRepository aircraftVisitRepository) {
        this.requirementTemplateRepository = requirementTemplateRepository;
        this.requirementRepository = requirementRepository;
        this.workAreaInstanceRepository = workAreaInstanceRepository;
        this.flightLegRepository = flightLegRepository;
        this.aircraftVisitRepository = aircraftVisitRepository;
    }

    @Transactional
    public GenerateRequirementsResult generateRequirements(UUID visitId, String aircraftCategory, String serviceType) {
        String tenantId = TenantContext.get();
        AircraftVisit visit = aircraftVisitRepository.findByIdAndTenantId(visitId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Visit not found: " + visitId));
        FlightLeg flight = flightLegRepository.findByIdAndTenantId(visit.getFlightLegId(), tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Flight not found"));

        Instant anchor = flight.getScheduledOnBlock() != null ? flight.getScheduledOnBlock()
                : flight.getEstimatedOnBlock() != null ? flight.getEstimatedOnBlock()
                : flight.getActualOnBlock();
        if (anchor == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Flight has no scheduled, estimated or actual on-block time to anchor requirements to");
        }

        List<RequirementTemplate> templates = requirementTemplateRepository
                .findByTenantIdAndAircraftCategoryAndServiceType(tenantId, aircraftCategory, serviceType);

        List<Requirement> created = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        String terminal = flight.getOriginTerminal() != null ? flight.getOriginTerminal() : flight.getDestinationTerminal();

        for (RequirementTemplate template : templates) {
            WorkAreaInstance instance = resolveInstance(tenantId, template.getWorkAreaMasterId(), terminal);
            if (instance == null) {
                skipped.add(template.getRoleOrType() + " (work area not configured at this terminal/shared scope)");
                continue;
            }
            Instant windowStart = anchor.plusSeconds(template.getOffsetMinutesFromOnBlock() * 60L);
            Instant windowEnd = windowStart.plusSeconds(template.getDurationMinutes() * 60L);
            Requirement requirement = Requirement.fromTemplate(tenantId, visitId, visit.getFlightLegId(),
                    instance.getId(), template.getRoleOrType(), template.getQuantity(), windowStart, windowEnd,
                    template.getTemplateVersion());
            requirementRepository.save(requirement);
            created.add(requirement);
        }
        return new GenerateRequirementsResult(created, skipped);
    }

    private WorkAreaInstance resolveInstance(String tenantId, UUID masterId, String terminal) {
        if (terminal != null) {
            var terminalMatch = workAreaInstanceRepository
                    .findByTenantIdAndMasterIdAndScopeAndTerminal(tenantId, masterId, WorkAreaInstance.SCOPE_TERMINAL, terminal);
            if (terminalMatch.isPresent() && terminalMatch.get().isActive()) {
                return terminalMatch.get();
            }
        }
        return workAreaInstanceRepository.findByTenantIdAndMasterIdAndScope(tenantId, masterId, WorkAreaInstance.SCOPE_SHARED)
                .stream()
                .filter(WorkAreaInstance::isActive)
                .findFirst()
                .orElse(null);
    }
}
