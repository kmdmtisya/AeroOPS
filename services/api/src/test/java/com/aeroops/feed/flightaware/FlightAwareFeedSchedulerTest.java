package com.aeroops.feed.flightaware;

import com.aeroops.config.TestJwtDecoderConfig;
import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.ingest.SourceEventRepository;
import com.aeroops.tenancy.TenantContext;
import com.fasterxml.jackson.databind.node.TextNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Proves the wiring — FlightAwareFeedScheduler.tick() correctly calls the (mocked, since
 * real AeroAPI credentials/usage charges/network don't belong in a test suite) client,
 * maps results, ingests them through the real IngestionService path, and triggers a
 * turnaround-pairing pass — the same role OpenSkyFeedSchedulerTest plays for OpenSky.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class FlightAwareFeedSchedulerTest {

    private static final String TENANT = "demo-airport";
    private static final String AIRPORT = "OMDB";

    @Autowired
    private FlightAwareFeedScheduler scheduler;

    @Autowired
    private FlightAwareFeedProperties properties;

    @Autowired
    private FlightLegRepository flightLegRepository;

    @Autowired
    private SourceEventRepository sourceEventRepository;

    @MockBean
    private FlightAwareClient flightAwareClient;

    @PersistenceContext
    private EntityManager entityManager;

    @BeforeEach
    void seedTenant() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT)
                .executeUpdate();

        properties.setEnabled(true);
        properties.setAirportIcao(AIRPORT);
        properties.setApiKey("test-api-key");
    }

    @Test
    void tick_isANoOp_whenDisabled() {
        properties.setEnabled(false);
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void tick_isANoOp_whenCredentialsAreMissing() {
        properties.setApiKey("");
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void tick_ingestsMappedFlights_andClearsContextAfterward() {
        when(flightAwareClient.fetchAirportFlights(anyString(), anyInt())).thenReturn(List.of(
                blankRecord("FA1", "EGLL", "OMDB")));

        scheduler.tick();

        Optional<FlightLeg> flight = flightLegRepository.findByTenantIdAndSourceSystemAndExternalId(
                TENANT, "FLIGHTAWARE", "FA1");
        assertThat(flight).isPresent();
        assertThat(flight.get().getOrigin()).isEqualTo("EGLL");
        assertThat(flight.get().getDestination()).isEqualTo("OMDB");
        assertThat(TenantContext.isBound()).isFalse();
        assertThat(scheduler.getLastSuccessfulSyncAt()).isNotNull();
        assertThat(scheduler.getLastErrorMessage()).isNull();
    }

    @Test
    void tick_skipsUnmappableRecords_withoutThrowing() {
        when(flightAwareClient.fetchAirportFlights(anyString(), anyInt())).thenReturn(List.of(
                blankRecord(null, null, null)));
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void isSyncInProgress_isFalse_betweenTicks() {
        // The re-entrancy guard (AtomicBoolean syncInProgress) always resets to false in
        // runSync()'s finally block, including on the success path — this proves that
        // reset actually happens rather than leaving the flag stuck true after a tick.
        when(flightAwareClient.fetchAirportFlights(anyString(), anyInt())).thenReturn(List.of());

        scheduler.tick();

        assertThat(scheduler.isSyncInProgress()).isFalse();
    }

    private static FlightAwareFlightRecord blankRecord(String faFlightId, String origin, String destination) {
        return new FlightAwareFlightRecord(
                faFlightId, faFlightId, null, null, null, null, null, List.of(),
                null, null,
                origin != null ? TextNode.valueOf(origin) : null,
                destination != null ? TextNode.valueOf(destination) : null,
                null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                null, false, false);
    }
}
