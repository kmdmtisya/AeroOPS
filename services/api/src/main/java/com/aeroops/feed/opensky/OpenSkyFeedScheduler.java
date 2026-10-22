package com.aeroops.feed.opensky;

import com.aeroops.flights.FlightEventPayload;
import com.aeroops.ingest.IngestResult;
import com.aeroops.ingest.IngestionService;
import com.aeroops.ingest.InboundEventEnvelopeRequest;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dev/demo-only real-world flight-data adapter — pulls real DXB arrivals/departures from
 * OpenSky Network and pushes them through the exact same {@link IngestionService#ingest}
 * path {@code SimulatedFeedScheduler} already uses, so every existing validation/dedup/audit
 * rule applies unchanged. This is explicitly NOT the roadmap's "approved partner feed" (that
 * remains gated on partner access and a G2 sign-off neither this nor any other step claims) —
 * see docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7 for the full list of what this feed can
 * and cannot provide (no scheduled times, "yesterday or earlier" only, no stand/turnaround/
 * incident data of any kind).
 *
 * <p>Guarded by both {@link OpenSkyFeedProperties#isEnabled()} and
 * {@link OpenSkyFeedProperties#hasCredentials()} — enabling this with no credentials
 * configured logs a warning once and does nothing further, rather than throwing on every tick.
 */
@Component
public class OpenSkyFeedScheduler {

    private static final Logger log = LoggerFactory.getLogger(OpenSkyFeedScheduler.class);

    private final OpenSkyFlightClient flightClient;
    private final OpenSkyFeedProperties properties;
    private final IngestionService ingestionService;
    private final ObjectMapper objectMapper;

    private boolean warnedAboutMissingCredentials = false;

    public OpenSkyFeedScheduler(OpenSkyFlightClient flightClient, OpenSkyFeedProperties properties,
                                 IngestionService ingestionService, ObjectMapper objectMapper) {
        this.flightClient = flightClient;
        this.properties = properties;
        this.ingestionService = ingestionService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${aeroops.opensky-feed.poll-interval-ms:3600000}")
    public void tick() {
        if (!properties.isEnabled()) {
            return;
        }
        if (!properties.hasCredentials()) {
            if (!warnedAboutMissingCredentials) {
                log.warn("aeroops.opensky-feed.enabled=true but no client-id/client-secret configured — " +
                        "the OpenSky feed will stay inactive. See docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7.");
                warnedAboutMissingCredentials = true;
            }
            return;
        }

        try {
            TenantContext.set(properties.getTenantId());
            ActorContext.set("opensky-feed");
            runOneTick();
        } finally {
            TenantContext.clear();
            ActorContext.clear();
        }
    }

    private void runOneTick() {
        String airport = properties.getAirportIcao();
        List<OpenSkyFlightRecord> arrivals = flightClient.fetchArrivals(airport);
        List<OpenSkyFlightRecord> departures = flightClient.fetchDepartures(airport);

        int fetched = arrivals.size() + departures.size();
        int mapped = 0;
        int ingestedAccepted = 0;

        for (OpenSkyFlightRecord record : arrivals) {
            mapped += ingestIfMappable(record, OpenSkyFlightMapper.Direction.ARRIVAL, airport) ? 1 : 0;
        }
        for (OpenSkyFlightRecord record : departures) {
            mapped += ingestIfMappable(record, OpenSkyFlightMapper.Direction.DEPARTURE, airport) ? 1 : 0;
        }

        log.info("OpenSky feed tick for {}: fetched={} ({} arrivals, {} departures), mapped={}, skipped={}",
                airport, fetched, arrivals.size(), departures.size(), mapped, fetched - mapped);
    }

    private boolean ingestIfMappable(OpenSkyFlightRecord record, OpenSkyFlightMapper.Direction direction, String airport) {
        Optional<FlightEventPayload> payload = OpenSkyFlightMapper.map(record, direction, airport);
        if (payload.isEmpty()) {
            return false;
        }

        Instant now = Instant.now();
        InboundEventEnvelopeRequest envelope = new InboundEventEnvelopeRequest(
                UUID.randomUUID().toString(), properties.getTenantId(), properties.getSource(),
                "flight.update", "1.0", now, now, "opensky-feed-" + UUID.randomUUID(),
                objectMapper.valueToTree(payload.get()));

        IngestResult result = ingestionService.ingest(envelope);
        log.debug("OpenSky feed ingest: status={} sourceEventId={}", result.status(), result.sourceEventId());
        return true;
    }
}
