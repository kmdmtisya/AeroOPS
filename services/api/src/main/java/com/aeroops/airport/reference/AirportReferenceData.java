package com.aeroops.airport.reference;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Static, in-memory airport-code → city/country/name lookup, loaded once at startup from
 * the bundled {@code airport-reference.json} resource — not a database table (this is
 * reference data the application ships with, not tenant-owned data) and not a live
 * third-party lookup service (an explicit scope decision: covers Dubai International plus
 * every ICAO code observed in this project's real OpenSky DXB traffic during development,
 * plus a representative spread of other major hubs — not full worldwide coverage).
 *
 * <p>See docs/AEROOPS_EXECUTION_PLAN_PHASE8.md for exactly which codes are covered. A code
 * outside the table resolves to {@link AirportInfo#unknown(String)} — city/country render
 * as "Not available," never a fabricated guess.
 */
@Component
public class AirportReferenceData {

    private static final Logger log = LoggerFactory.getLogger(AirportReferenceData.class);
    private static final String RESOURCE_PATH = "airport-reference.json";

    private final Map<String, AirportInfo> byCode = new ConcurrentHashMap<>();

    public AirportReferenceData() {
        load();
    }

    private void load() {
        ObjectMapper objectMapper = new ObjectMapper();
        try (var inputStream = new ClassPathResource(RESOURCE_PATH).getInputStream()) {
            List<Entry> entries = objectMapper.readValue(inputStream, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, Entry.class));
            for (Entry entry : entries) {
                for (String code : entry.codes) {
                    byCode.put(code.toUpperCase(), new AirportInfo(code.toUpperCase(),
                            firstIataCode(entry.codes, code), entry.name, entry.city, entry.country));
                }
            }
            log.info("Loaded {} airport reference entries covering {} codes", entries.size(), byCode.size());
        } catch (IOException e) {
            log.warn("Could not load airport reference data from {} — city/country enrichment will show " +
                    "\"Not available\" for every code until this is fixed: {}", RESOURCE_PATH, e.getMessage());
        }
    }

    /** The first 3-letter code in the entry's own code list is treated as the IATA code,
     * since this reference file lists ICAO then IATA (or ICAO only) per entry — a
     * best-effort heuristic for this static dataset, not a general ICAO/IATA rule. */
    private static String firstIataCode(List<String> codes, String self) {
        return codes.stream().filter(c -> c.length() == 3).findFirst().orElse(null);
    }

    public AirportInfo lookup(String icaoCode) {
        if (icaoCode == null) {
            return AirportInfo.unknown(null);
        }
        return byCode.getOrDefault(icaoCode.toUpperCase(), AirportInfo.unknown(icaoCode));
    }

    private static final class Entry {
        public List<String> codes;
        public String name;
        public String city;
        public String country;
    }
}
