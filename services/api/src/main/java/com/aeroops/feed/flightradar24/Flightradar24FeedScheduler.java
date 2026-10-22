package com.aeroops.feed.flightradar24;

import com.aeroops.feed.ProviderFlightRecord;
import com.aeroops.feed.ProviderFlightRecordMapper;
import com.aeroops.flights.FlightEventPayload;
import com.aeroops.ingest.IngestResult;
import com.aeroops.ingest.IngestionService;
import com.aeroops.ingest.InboundEventEnvelopeRequest;
import com.aeroops.radar.Flightradar24Client;
import com.aeroops.radar.Flightradar24PositionRecord;
import com.aeroops.radar.Flightradar24Properties;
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
 * Pushes Flightradar24 live-position records through the exact same {@link
 * IngestionService#ingest} path every other feed uses, so flights it ingests appear in
 * the Flight Board and are eligible for the same manual stand-assignment/incident/
 * turnaround-pairing workflows as any other flight — no bespoke "FR24 module" is needed
 * elsewhere; this is the only new code required to make that happen.
 *
 * <p>Reuses {@code com.aeroops.radar.Flightradar24Client}/{@code Flightradar24Properties}
 * (the same live-positions call and credentials already backing the live radar page)
 * rather than a second HTTP client — see {@link Flightradar24FeedProperties}'s javadoc.
 * Guarded by both this feed's own {@code enabled} flag and the shared properties'
 * {@code hasCredentials()}, matching every other feed scheduler's convention.
 */
@Component
public class Flightradar24FeedScheduler {

    private static final Logger log = LoggerFactory.getLogger(Flightradar24FeedScheduler.class);

    private final Flightradar24Client client;
    private final Flightradar24Properties liveProperties;
    private final Flightradar24FeedProperties feedProperties;
    private final IngestionService ingestionService;
    private final ObjectMapper objectMapper;

    private boolean warnedAboutMissingCredentials = false;

    public Flightradar24FeedScheduler(Flightradar24Client client, Flightradar24Properties liveProperties,
                                       Flightradar24FeedProperties feedProperties, IngestionService ingestionService,
                                       ObjectMapper objectMapper) {
        this.client = client;
        this.liveProperties = liveProperties;
        this.feedProperties = feedProperties;
        this.ingestionService = ingestionService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${aeroops.flightradar24-feed.poll-interval-ms:60000}")
    public void tick() {
        if (!feedProperties.isEnabled()) {
            return;
        }
        if (!liveProperties.hasCredentials()) {
            if (!warnedAboutMissingCredentials) {
                log.warn("aeroops.flightradar24-feed.enabled=true but aeroops.flightradar24.api-token is blank — " +
                        "the Flightradar24 flight feed will stay inactive. See docs/AEROOPS_EXECUTION_PLAN_PHASE9.md.");
                warnedAboutMissingCredentials = true;
            }
            return;
        }

        try {
            TenantContext.set(feedProperties.getTenantId());
            ActorContext.set("flightradar24-feed");
            runOneTick();
        } finally {
            TenantContext.clear();
            ActorContext.clear();
        }
    }

    private void runOneTick() {
        List<Flightradar24PositionRecord> fetched = client.fetchLivePositions(liveProperties.getBounds());

        int mapped = 0;
        for (Flightradar24PositionRecord record : fetched) {
            mapped += ingestIfMappable(record) ? 1 : 0;
        }

        log.info("Flightradar24 flight-feed tick: fetched={}, mapped={}, skipped={}",
                fetched.size(), mapped, fetched.size() - mapped);
    }

    private boolean ingestIfMappable(Flightradar24PositionRecord record) {
        Optional<ProviderFlightRecord> providerRecord = Flightradar24FlightMapper.map(record);
        if (providerRecord.isEmpty()) {
            return false;
        }
        FlightEventPayload payload = ProviderFlightRecordMapper.toPayload(providerRecord.get());

        Instant now = Instant.now();
        InboundEventEnvelopeRequest envelope = new InboundEventEnvelopeRequest(
                UUID.randomUUID().toString(), feedProperties.getTenantId(), feedProperties.getSource(),
                "flight.update", "1.0", now, now, "flightradar24-feed-" + UUID.randomUUID(),
                objectMapper.valueToTree(payload));

        IngestResult result = ingestionService.ingest(envelope);
        log.debug("Flightradar24 feed ingest: status={} sourceEventId={}", result.status(), result.sourceEventId());
        return true;
    }
}
