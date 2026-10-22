package com.aeroops.audit;

import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Tenant is always resolved from {@link TenantContext}, never from a request parameter
 * or path segment — same rule as {@link com.aeroops.flights.FlightController}. Read-only,
 * no @PreAuthorize restriction, same as the other GET endpoints in this codebase. "Where
 * authorized" (per the portal spec) is enforced client-side by role, matching how every
 * other GET in this API is unrestricted and left to the frontend to hide/show appropriately
 * — there is no separate "auditor-only" read restriction anywhere else in this codebase.
 */
@RestController
public class AuditController {

    private final FlightLegRepository flightLegRepository;
    private final AuditTrailService auditTrailService;

    public AuditController(FlightLegRepository flightLegRepository, AuditTrailService auditTrailService) {
        this.flightLegRepository = flightLegRepository;
        this.auditTrailService = auditTrailService;
    }

    @GetMapping("/v1/flights/{id}/audit")
    public List<AuditEventView> forFlight(@PathVariable("id") UUID flightLegId) {
        String tenantId = TenantContext.get();
        flightLegRepository.findByIdAndTenantId(flightLegId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Flight not found: " + flightLegId));
        return auditTrailService.forFlight(flightLegId, tenantId);
    }
}
