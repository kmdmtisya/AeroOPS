package com.aeroops.airport.reference;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exposes {@link AirportReferenceData}'s static code -> city/name/country lookup for
 * arbitrary codes — backs per-flight city labels on the Live Flight Board's Departures/
 * Arrivals tiles (the dashboard endpoint's own topOrigins/topDestinations only enrich its
 * own top-N aggregates, not every flight's own route). Read-only, no tenant scoping
 * needed — this is shipped-with-the-app static reference data, not tenant-owned.
 */
@RestController
public class AirportReferenceController {

    private final AirportReferenceData referenceData;

    public AirportReferenceController(AirportReferenceData referenceData) {
        this.referenceData = referenceData;
    }

    @GetMapping("/v1/airports/reference")
    public Map<String, AirportInfo> lookup(@RequestParam(required = false) List<String> codes) {
        Map<String, AirportInfo> result = new LinkedHashMap<>();
        if (codes == null) {
            return result;
        }
        for (String code : codes) {
            if (code == null || code.isBlank()) {
                continue;
            }
            result.put(code.toUpperCase(), referenceData.lookup(code));
        }
        return result;
    }
}
