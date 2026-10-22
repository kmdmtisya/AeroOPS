package com.aeroops.feed.flightaware;

import com.aeroops.feed.ProviderFlightRecord;
import com.aeroops.feed.ProviderFlightRecordMapper;
import com.aeroops.flights.FlightEventPayload;
import com.aeroops.ingest.IngestResult;
import com.aeroops.ingest.IngestionService;
import com.aeroops.ingest.InboundEventEnvelopeRequest;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import com.aeroops.turnarounds.TurnaroundPairingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real-world flight-data adapter for FlightAware AeroAPI — a second, parallel, opt-in
 * provider alongside {@code com.aeroops.feed.opensky}, pushed through the exact same
 * {@link IngestionService#ingest} path every other feed uses, so every existing
 * validation/dedup/audit rule applies unchanged. NOT the roadmap's "approved partner
 * feed." See docs/AEROOPS_EXECUTION_PLAN_PHASE7.md for the full writeup, including the
 * standing "field mapping is an unverified hypothesis" caveat and the fact that AeroAPI,
 * unlike OpenSky, is usage-billed with no free sandbox tier.
 *
 * <p>Guard order mirrors {@code OpenSkyFeedScheduler}: enabled -> has credentials (warns
 * once, not every tick) -> re-entrancy guard (satisfies the request's "prevent overlapping
 * synchronization jobs" literally via an in-memory flag; Spring's own {@code fixedDelay}
 * scheduling already prevents overlap for a single instance, so this guard's real value is
 * if this ever runs across multiple instances or a manual-refresh call races a scheduled
 * tick) -> bind TenantContext/ActorContext -> fetch -> map -> ingest -> run turnaround
 * pairing over whatever this batch touched.
 */
@Component
public class FlightAwareFeedScheduler {

    private static final Logger log = LoggerFactory.getLogger(FlightAwareFeedScheduler.class);

    private final FlightAwareClient flightAwareClient;
    private final FlightAwareFeedProperties properties;
    private final IngestionService ingestionService;
    private final TurnaroundPairingService turnaroundPairingService;
    private final ObjectMapper objectMapper;

    private final AtomicBoolean syncInProgress = new AtomicBoolean(false);
    private boolean warnedAboutMissingCredentials = false;

    private volatile Instant lastSuccessfulSyncAt;
    private volatile String lastErrorMessage;

    public FlightAwareFeedScheduler(FlightAwareClient flightAwareClient, FlightAwareFeedProperties properties,
                                     IngestionService ingestionService, TurnaroundPairingService turnaroundPairingService,
                                     ObjectMapper objectMapper) {
        this.flightAwareClient = flightAwareClient;
        this.properties = properties;
        this.ingestionService = ingestionService;
        this.turnaroundPairingService = turnaroundPairingService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${aeroops.flightaware-feed.poll-interval-ms:3600000}")
    public void tick() {
        if (!properties.isEnabled()) {
            return;
        }
        if (!properties.hasCredentials()) {
            if (!warnedAboutMissingCredentials) {
                log.warn("aeroops.flightaware-feed.enabled=true but no api-key configured — the " +
                        "FlightAware feed will stay inactive. See docs/AEROOPS_EXECUTION_PLAN_PHASE7.md.");
                warnedAboutMissingCredentials = true;
            }
            return;
        }
        runSync();
    }

    /** Also callable directly by the manual-refresh admin endpoint — see
     * FlightAwareAdminController. Returns false (and leaves lastErrorMessage set) if a
     * sync was already in progress, so the caller can report that distinctly from "a
     * sync ran and found nothing." */
    public boolean runSync() {
        if (!syncInProgress.compareAndSet(false, true)) {
            log.info("FlightAware sync already in progress — skipping overlapping request.");
            return false;
        }
        try {
            TenantContext.set(properties.getTenantId());
            ActorContext.set("flightaware-feed");
            doSync();
            lastSuccessfulSyncAt = Instant.now();
            lastErrorMessage = null;
            return true;
        } catch (Exception e) {
            lastErrorMessage = e.getMessage();
            log.warn("FlightAware sync failed: {}", e.getMessage());
            return false;
        } finally {
            TenantContext.clear();
            ActorContext.clear();
            syncInProgress.set(false);
        }
    }

    private void doSync() {
        String airport = properties.getAirportIcao();
        List<FlightAwareFlightRecord> rawRecords = flightAwareClient.fetchAirportFlights(
                airport, properties.getImportWindowHours());

        int mapped = 0;
        for (FlightAwareFlightRecord raw : rawRecords) {
            Optional<ProviderFlightRecord> providerRecord = FlightAwareFlightMapper.map(raw);
            if (providerRecord.isEmpty()) continue;
            ingest(providerRecord.get());
            mapped++;
        }

        log.info("FlightAware feed sync for {}: fetched={}, mapped={}, skipped={}",
                airport, rawRecords.size(), mapped, rawRecords.size() - mapped);

        turnaroundPairingService.proposePairingsForAirport(airport, properties.getMaxTurnaroundIntervalMinutes());
    }

    private void ingest(ProviderFlightRecord record) {
        FlightEventPayload payload = ProviderFlightRecordMapper.toPayload(record);
        Instant now = Instant.now();
        InboundEventEnvelopeRequest envelope = new InboundEventEnvelopeRequest(
                UUID.randomUUID().toString(), properties.getTenantId(), properties.getSource(),
                "flight.update", "1.0", now, now, "flightaware-feed-" + UUID.randomUUID(),
                objectMapper.valueToTree(payload));

        IngestResult result = ingestionService.ingest(envelope);
        log.debug("FlightAware feed ingest: status={} sourceEventId={}", result.status(), result.sourceEventId());
    }

    public Instant getLastSuccessfulSyncAt() {
        return lastSuccessfulSyncAt;
    }

    public String getLastErrorMessage() {
        return lastErrorMessage;
    }

    public boolean isSyncInProgress() {
        return syncInProgress.get();
    }
}
