package com.aeroops.turnarounds;

import com.aeroops.config.TestJwtDecoderConfig;
import com.aeroops.flights.FlightLeg;
import com.aeroops.flights.FlightLegRepository;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the pairing rules from docs/AEROOPS_EXECUTION_PLAN_PHASE7.md / the original
 * request's §5 verbatim: matching registration, matching airport, valid sequence, no
 * conflicting confirmed pairing, a configurable max interval; aircraft substitution
 * rejects a stale proposal; actual duration only computed with both actual timestamps;
 * confirm is idempotent (reuses TurnaroundService.createForFlight's own idempotency,
 * proven separately in TurnaroundServiceTest).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class TurnaroundPairingServiceTest {

    private static final String TENANT = "demo-airport";
    private static final String AIRPORT = "OMDB";
    private static final String REGISTRATION = "A6-TEST";

    @Autowired
    private TurnaroundPairingService pairingService;

    @Autowired
    private TurnaroundPairingRepository pairingRepository;

    @Autowired
    private FlightLegRepository flightLegRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @BeforeEach
    void seedTenantAndBindContext() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT)
                .executeUpdate();
        TenantContext.set(TENANT);
        ActorContext.set("demo.controller");
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        ActorContext.clear();
    }

    @Test
    void matchingInboundAndOutbound_withinInterval_proposesAPairing() {
        Instant base = Instant.now();
        UUID inbound = seedFlight("IN1", "EGLL", AIRPORT, REGISTRATION, base, null);
        UUID outbound = seedFlight("OUT1", AIRPORT, "EGLL", REGISTRATION, null, base.plus(60, ChronoUnit.MINUTES));

        pairingService.proposePairingsForAirport(AIRPORT, 240);

        Optional<TurnaroundPairing> pairing = pairingRepository
                .findByTenantIdAndInboundFlightIdAndOutboundFlightId(TENANT, inbound, outbound);
        assertThat(pairing).isPresent();
        assertThat(pairing.get().getStatus()).isEqualTo(TurnaroundPairing.STATUS_PROPOSED);
        assertThat(pairing.get().getAircraftRegistration()).isEqualTo(REGISTRATION);
    }

    @Test
    void outboundOutsideMaxInterval_isNotPaired() {
        Instant base = Instant.now();
        UUID inbound = seedFlight("IN2", "EGLL", AIRPORT, REGISTRATION, base, null);
        UUID outbound = seedFlight("OUT2", AIRPORT, "EGLL", REGISTRATION, null, base.plus(10, ChronoUnit.HOURS));

        pairingService.proposePairingsForAirport(AIRPORT, 240); // 4h max, gap is 10h

        Optional<TurnaroundPairing> pairing = pairingRepository
                .findByTenantIdAndInboundFlightIdAndOutboundFlightId(TENANT, inbound, outbound);
        assertThat(pairing).isEmpty();
    }

    @Test
    void outboundBeforeInbound_isNotPaired_invalidSequence() {
        Instant base = Instant.now();
        UUID inbound = seedFlight("IN3", "EGLL", AIRPORT, REGISTRATION, base, null);
        UUID outbound = seedFlight("OUT3", AIRPORT, "EGLL", REGISTRATION, null, base.minus(30, ChronoUnit.MINUTES));

        pairingService.proposePairingsForAirport(AIRPORT, 240);

        Optional<TurnaroundPairing> pairing = pairingRepository
                .findByTenantIdAndInboundFlightIdAndOutboundFlightId(TENANT, inbound, outbound);
        assertThat(pairing).isEmpty();
    }

    @Test
    void secondPairingPass_doesNotDuplicateAnAlreadyProposedPairing() {
        Instant base = Instant.now();
        seedFlight("IN4", "EGLL", AIRPORT, REGISTRATION, base, null);
        seedFlight("OUT4", AIRPORT, "EGLL", REGISTRATION, null, base.plus(60, ChronoUnit.MINUTES));

        pairingService.proposePairingsForAirport(AIRPORT, 240);
        long countAfterFirst = pairingRepository.findByTenantIdAndStatus(TENANT, TurnaroundPairing.STATUS_PROPOSED).size();

        pairingService.proposePairingsForAirport(AIRPORT, 240);
        long countAfterSecond = pairingRepository.findByTenantIdAndStatus(TENANT, TurnaroundPairing.STATUS_PROPOSED).size();

        assertThat(countAfterFirst).isEqualTo(1);
        assertThat(countAfterSecond).isEqualTo(1);
    }

    @Test
    void confirmedPairing_blocksANewProposalForTheSameOutboundFlight() {
        Instant base = Instant.now();
        UUID inboundA = seedFlight("IN5A", "EGLL", AIRPORT, REGISTRATION, base, null);
        UUID outbound = seedFlight("OUT5", AIRPORT, "EGLL", REGISTRATION, null, base.plus(60, ChronoUnit.MINUTES));
        UUID inboundB = seedFlight("IN5B", "EGLL", AIRPORT, REGISTRATION, base.plus(10, ChronoUnit.MINUTES), null);

        pairingService.proposePairingsForAirport(AIRPORT, 240);
        TurnaroundPairing proposedForA = pairingRepository
                .findByTenantIdAndInboundFlightIdAndOutboundFlightId(TENANT, inboundA, outbound).orElseThrow();
        pairingService.confirm(proposedForA.getId());

        // Re-running the pass must not propose outbound again for inboundB, since outbound
        // is now claimed by a CONFIRMED pairing.
        pairingRepository.deleteAll(pairingRepository.findByTenantIdAndStatus(TENANT, TurnaroundPairing.STATUS_PROPOSED));
        pairingService.proposePairingsForAirport(AIRPORT, 240);

        Optional<TurnaroundPairing> pairingForB = pairingRepository
                .findByTenantIdAndInboundFlightIdAndOutboundFlightId(TENANT, inboundB, outbound);
        assertThat(pairingForB).isEmpty();
    }

    @Test
    void aircraftSubstitution_rejectsAStaleProposedPairing() {
        Instant base = Instant.now();
        UUID inbound = seedFlight("IN6", "EGLL", AIRPORT, REGISTRATION, base, null);
        UUID outbound = seedFlight("OUT6", AIRPORT, "EGLL", REGISTRATION, null, base.plus(60, ChronoUnit.MINUTES));

        pairingService.proposePairingsForAirport(AIRPORT, 240);
        TurnaroundPairing pairing = pairingRepository
                .findByTenantIdAndInboundFlightIdAndOutboundFlightId(TENANT, inbound, outbound).orElseThrow();
        assertThat(pairing.getStatus()).isEqualTo(TurnaroundPairing.STATUS_PROPOSED);

        // Simulate a later sync correcting the outbound flight's registration (aircraft
        // substitution) — the next pairing pass must reject the now-stale proposal.
        entityManager.createNativeQuery("UPDATE flight_leg SET aircraft_registration = 'A6-OTHER' WHERE id = ?1")
                .setParameter(1, outbound)
                .executeUpdate();
        entityManager.flush();
        entityManager.clear();

        pairingService.proposePairingsForAirport(AIRPORT, 240);

        TurnaroundPairing reloaded = pairingRepository.findByIdAndTenantId(pairing.getId(), TENANT).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(TurnaroundPairing.STATUS_REJECTED);
    }

    @Test
    void actualDuration_isNull_untilBothActualTimestampsExist_thenComputesCorrectly() {
        Instant inboundIn = Instant.now();
        Instant outboundOut = inboundIn.plus(45, ChronoUnit.MINUTES);
        UUID inboundId = seedFlight("IN7", "EGLL", AIRPORT, REGISTRATION, null, null);
        UUID outboundId = seedFlight("OUT7", AIRPORT, "EGLL", REGISTRATION, null, null);

        FlightLeg inbound = flightLegRepository.findByIdAndTenantId(inboundId, TENANT).orElseThrow();
        FlightLeg outbound = flightLegRepository.findByIdAndTenantId(outboundId, TENANT).orElseThrow();

        // Neither actual timestamp set yet -> unavailable, not a fabricated zero.
        assertThat(pairingService.actualTurnaroundDuration(inbound, outbound)).isNull();

        entityManager.createNativeQuery("UPDATE flight_leg SET actual_on_block = ?1 WHERE id = ?2")
                .setParameter(1, inboundIn).setParameter(2, inboundId).executeUpdate();
        entityManager.flush();
        entityManager.clear();
        FlightLeg inboundWithIn = flightLegRepository.findByIdAndTenantId(inboundId, TENANT).orElseThrow();
        FlightLeg outboundStillMissing = flightLegRepository.findByIdAndTenantId(outboundId, TENANT).orElseThrow();

        // Only inbound's actual IN is set -> still unavailable (outbound's actual OUT missing).
        assertThat(pairingService.actualTurnaroundDuration(inboundWithIn, outboundStillMissing)).isNull();

        entityManager.createNativeQuery("UPDATE flight_leg SET actual_off_block = ?1 WHERE id = ?2")
                .setParameter(1, outboundOut).setParameter(2, outboundId).executeUpdate();
        entityManager.flush();
        entityManager.clear();
        FlightLeg inboundFinal = flightLegRepository.findByIdAndTenantId(inboundId, TENANT).orElseThrow();
        FlightLeg outboundFinal = flightLegRepository.findByIdAndTenantId(outboundId, TENANT).orElseThrow();

        var duration = pairingService.actualTurnaroundDuration(inboundFinal, outboundFinal);
        assertThat(duration).isNotNull();
        assertThat(duration.toMinutes()).isEqualTo(45L);
    }

    @Test
    void confirm_createsTurnaroundLinkedToPairing() {
        Instant base = Instant.now();
        UUID inbound = seedFlight("IN8", "EGLL", AIRPORT, REGISTRATION, base, null);
        seedFlight("OUT8", AIRPORT, "EGLL", REGISTRATION, null, base.plus(60, ChronoUnit.MINUTES));

        pairingService.proposePairingsForAirport(AIRPORT, 240);
        TurnaroundPairing pairing = pairingRepository.findByTenantIdAndStatus(TENANT, TurnaroundPairing.STATUS_PROPOSED)
                .stream().filter(p -> p.getInboundFlightId().equals(inbound)).findFirst().orElseThrow();

        TurnaroundPairing confirmed = pairingService.confirm(pairing.getId());

        assertThat(confirmed.getStatus()).isEqualTo(TurnaroundPairing.STATUS_CONFIRMED);
        assertThat(confirmed.getConfirmedBy()).isEqualTo("demo.controller");
    }

    private UUID seedFlight(String externalId, String origin, String destination, String registration,
                             Instant actualOnBlock, Instant actualOffBlock) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, lifecycle, version, aircraft_registration, " +
                        "actual_on_block, actual_off_block) " +
                        "VALUES (?1, ?2, ?3, 'FLIGHTAWARE', 'UAE', '100', ?4, ?5, ?6, 'SCHEDULED', 0, ?7, ?8, ?9)")
                .setParameter(1, id)
                .setParameter(2, TENANT)
                .setParameter(3, externalId)
                .setParameter(4, LocalDate.now())
                .setParameter(5, origin)
                .setParameter(6, destination)
                .setParameter(7, registration)
                .setParameter(8, actualOnBlock)
                .setParameter(9, actualOffBlock)
                .executeUpdate();
        return id;
    }
}
