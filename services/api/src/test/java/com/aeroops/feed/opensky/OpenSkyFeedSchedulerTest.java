package com.aeroops.feed.opensky;

import com.aeroops.config.TestJwtDecoderConfig;
import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.ingest.SourceEventRepository;
import com.aeroops.tenancy.TenantContext;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Proves the wiring — OpenSkyFeedScheduler.tick() correctly calls the (mocked, since real
 * OpenSky credentials/credits/network don't belong in a test suite) flight client, maps
 * results, and ingests them through the real IngestionService path — the same role
 * SimulatedFeedSchedulerTest plays for the simulated feed. OpenSkyFlightMapperTest covers
 * the mapping logic itself in isolation.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class OpenSkyFeedSchedulerTest {

    private static final String TENANT = "demo-airport";
    private static final String AIRPORT = "OMDB";

    @Autowired
    private OpenSkyFeedScheduler scheduler;

    @Autowired
    private OpenSkyFeedProperties properties;

    @Autowired
    private FlightLegRepository flightLegRepository;

    @Autowired
    private SourceEventRepository sourceEventRepository;

    @MockBean
    private OpenSkyFlightClient flightClient;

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
        properties.setClientId("test-client-id");
        properties.setClientSecret("test-client-secret");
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
        properties.setClientId("");
        properties.setClientSecret("");
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void tick_ingestsMappedArrivalsAndDepartures_andClearsContextAfterward() {
        when(flightClient.fetchArrivals(AIRPORT)).thenReturn(List.of(
                new OpenSkyFlightRecord("UAE202", "EGLL", AIRPORT, 1_700_000_000L, 1_700_010_000L)));
        when(flightClient.fetchDepartures(AIRPORT)).thenReturn(List.of(
                new OpenSkyFlightRecord("UAE203", AIRPORT, "EGLL", 1_700_000_000L, 1_700_010_000L)));

        scheduler.tick();

        Optional<FlightLeg> arrival = flightLegRepository.findByTenantIdAndSourceSystemAndExternalId(
                TENANT, "OPENSKY_NETWORK", "OPENSKY-UAE202-ARRIVAL-2023-11-15");
        Optional<FlightLeg> departure = flightLegRepository.findByTenantIdAndSourceSystemAndExternalId(
                TENANT, "OPENSKY_NETWORK", "OPENSKY-UAE203-DEPARTURE-2023-11-14");

        assertThat(arrival).isPresent();
        assertThat(arrival.get().getLifecycle()).isEqualTo("ON_BLOCK");
        assertThat(departure).isPresent();
        assertThat(departure.get().getLifecycle()).isEqualTo("OFF_BLOCK");
        assertThat(TenantContext.isBound()).isFalse();
    }

    @Test
    void tick_skipsUnmappableRecords_withoutThrowing() {
        when(flightClient.fetchArrivals(AIRPORT)).thenReturn(List.of(
                new OpenSkyFlightRecord(null, "EGLL", AIRPORT, 1_700_000_000L, 1_700_010_000L)));
        when(flightClient.fetchDepartures(AIRPORT)).thenReturn(List.of());
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void tick_withNoFlightsReturned_isANoOp_notAnError() {
        when(flightClient.fetchArrivals(any())).thenReturn(List.of());
        when(flightClient.fetchDepartures(any())).thenReturn(List.of());
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }
}
