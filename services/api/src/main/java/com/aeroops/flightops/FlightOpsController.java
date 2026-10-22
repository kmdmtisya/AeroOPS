package com.aeroops.flightops;

import com.aeroops.airport.AirportTenant;
import com.aeroops.airport.AirportTenantRepository;
import com.aeroops.airport.reference.AirportReferenceData;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.TenantContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Read-only, tenant-scoped flight-operations dashboard aggregate — the "Live Flight
 * Board"'s single data source, computed entirely from already-ingested
 * {@code flight_leg} rows (never a per-request call to OpenSky/FlightAware), so every
 * viewer polling this endpoint shares the same synchronized data rather than generating
 * separate provider requests, per the request's §4 instruction. Tenant is always resolved
 * from {@link TenantContext}, never a request parameter — same rule as every other
 * controller in this codebase. No {@code @PreAuthorize}: read-only, same as every other
 * GET.
 */
@RestController
public class FlightOpsController {

    private final FlightLegRepository flightLegRepository;
    private final AirportTenantRepository airportTenantRepository;
    private final FlightOpsMetricsService metricsService;

    public FlightOpsController(FlightLegRepository flightLegRepository,
                                AirportTenantRepository airportTenantRepository,
                                AirportReferenceData airportReferenceData) {
        this.flightLegRepository = flightLegRepository;
        this.airportTenantRepository = airportTenantRepository;
        this.metricsService = new FlightOpsMetricsService(airportReferenceData);
    }

    @GetMapping("/v1/dashboard/flight-ops")
    public ResponseEntity<FlightOpsDashboardView> dashboard(
            @RequestParam(required = false) FlightOpsQuery.Direction direction,
            @RequestParam(required = false) Instant rangeStart,
            @RequestParam(required = false) Instant rangeEnd,
            @RequestParam(required = false) String airline,
            @RequestParam(required = false) String terminal,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) FlightOpsQuery.StatusFilter status
    ) {
        String tenantId = TenantContext.get();
        AirportTenant airport = airportTenantRepository.findById(tenantId).orElse(null);
        if (airport == null) {
            return ResponseEntity.notFound().build();
        }

        FlightOpsQuery query = new FlightOpsQuery(
                direction != null ? direction : FlightOpsQuery.Direction.ALL,
                rangeStart, rangeEnd, airline, terminal, city,
                status != null ? status : FlightOpsQuery.StatusFilter.ALL);

        var flights = flightLegRepository.findByTenantId(tenantId);
        FlightOpsDashboardView view = metricsService.compute(flights, airport, query, Instant.now());
        return ResponseEntity.ok(view);
    }
}
