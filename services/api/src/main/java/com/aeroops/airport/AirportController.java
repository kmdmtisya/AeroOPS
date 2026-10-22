package com.aeroops.airport;

import com.aeroops.tenancy.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Tenant is always resolved from {@link TenantContext}, never from a request parameter
 * or path segment — same rule as {@link com.aeroops.flights.FlightController}. Read-only,
 * no @PreAuthorize restriction, same as the other GET endpoints in this codebase.
 */
@RestController
public class AirportController {

    private final AirportTenantRepository airportTenantRepository;

    public AirportController(AirportTenantRepository airportTenantRepository) {
        this.airportTenantRepository = airportTenantRepository;
    }

    @GetMapping("/v1/airport")
    public AirportView get() {
        String tenantId = TenantContext.get();
        return airportTenantRepository.findById(tenantId)
                .map(AirportView::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Airport tenant not found: " + tenantId));
    }
}
