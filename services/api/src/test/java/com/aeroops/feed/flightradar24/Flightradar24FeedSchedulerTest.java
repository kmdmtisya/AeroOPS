package com.aeroops.feed.flightradar24;

import com.aeroops.config.TestJwtDecoderConfig;
import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.ingest.SourceEventRepository;
import com.aeroops.radar.Flightradar24Client;
import com.aeroops.radar.Flightradar24PositionRecord;
import com.aeroops.radar.Flightradar24Properties;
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
 * Proves the wiring — Flightradar24FeedScheduler.tick() correctly calls the (mocked)
 * shared Flightradar24Client, maps results, and ingests them through the real
 * IngestionService path — same role OpenSkyFeedSchedulerTest plays for its feed.
 * Flightradar24FlightMapperTest covers the mapping logic itself in isolation.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class Flightradar24FeedSchedulerTest {

    private static final String TENANT = "demo-airport";

    @Autowired
    private Flightradar24FeedScheduler scheduler;

    @Autowired
    private Flightradar24FeedProperties feedProperties;

    @Autowired
    private Flightradar24Properties liveProperties;

    @Autowired
    private FlightLegRepository flightLegRepository;

    @Autowired
    private SourceEventRepository sourceEventRepository;

    @MockBean
    private Flightradar24Client client;

    @PersistenceContext
    private EntityManager entityManager;

    @BeforeEach
    void seedTenant() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT)
                .executeUpdate();

        feedProperties.setEnabled(true);
        feedProperties.setTenantId(TENANT);
        liveProperties.setApiToken("test-token");
    }

    private static Flightradar24PositionRecord sampleRecord(String fr24Id) {
        return new Flightradar24PositionRecord(
                fr24Id, "SK7679", "SAS7679", 35.0, -7.0, 219, 37000, 440, 64,
                "0734", "2026-10-22T11:34:58Z", "ADSB", "4CAD41", "A20N", "EI-SIN", "SAS",
                "SL", "ARN", "ESSA", "FUE", "GCFV", null);
    }

    @Test
    void tick_isANoOp_whenDisabled() {
        feedProperties.setEnabled(false);
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void tick_isANoOp_whenCredentialsAreMissing() {
        liveProperties.setApiToken("");
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void tick_ingestsMappedPosition_andClearsContextAfterward() {
        when(client.fetchLivePositions(any())).thenReturn(List.of(sampleRecord("333ca4a2")));

        scheduler.tick();

        Optional<FlightLeg> flight = flightLegRepository.findByTenantIdAndSourceSystemAndExternalId(
                TENANT, "FLIGHTRADAR24", "FR24-333ca4a2");

        assertThat(flight).isPresent();
        assertThat(flight.get().getOrigin()).isEqualTo("ESSA");
        assertThat(flight.get().getDestination()).isEqualTo("GCFV");
        assertThat(TenantContext.isBound()).isFalse();
    }

    @Test
    void tick_skipsUnmappableRecords_withoutThrowing() {
        Flightradar24PositionRecord noOrigin = new Flightradar24PositionRecord(
                "a2", "SK7679", "SAS7679", 35.0, -7.0, null, null, null, null,
                null, null, "ADSB", null, null, null, null, null, null, null, null, null, null);
        when(client.fetchLivePositions(any())).thenReturn(List.of(noOrigin));
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }

    @Test
    void tick_withNoPositionsReturned_isANoOp_notAnError() {
        when(client.fetchLivePositions(any())).thenReturn(List.of());
        long before = sourceEventRepository.count();

        scheduler.tick();

        assertThat(sourceEventRepository.count()).isEqualTo(before);
    }
}
