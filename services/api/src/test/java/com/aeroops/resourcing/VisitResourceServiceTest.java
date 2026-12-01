package com.aeroops.resourcing;

import com.aeroops.config.TestJwtDecoderConfig;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Covers AircraftVisitService's get-or-create/impact-review behavior and
 * VisitResourceService's requirement generation — including the "work area not configured
 * at this terminal" skip path (never invents an instance to fill the gap) and the
 * terminal-match happy path.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class VisitResourceServiceTest {

    private static final String TENANT = "visit-resource-service-test";

    @Autowired
    private AircraftVisitService aircraftVisitService;

    @Autowired
    private VisitResourceService visitResourceService;

    @Autowired
    private AircraftVisitRepository aircraftVisitRepository;

    @Autowired
    private RequirementRepository requirementRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID flightLegId;

    @BeforeEach
    void seedTenantAndFlight() {
        TenantContext.set(TENANT);
        ActorContext.set("test");
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT).executeUpdate();

        flightLegId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, origin_terminal, scheduled_on_block, lifecycle, version) " +
                        "VALUES (?1, ?2, 'VRS-EXT-1', 'SIMULATOR', 'SA', 'SA0000', ?3, 'CPT', 'JNB', 'T1', ?4, 'ON_BLOCK', 0)")
                .setParameter(1, flightLegId).setParameter(2, TENANT)
                .setParameter(3, LocalDate.of(2026, 11, 18))
                .setParameter(4, Instant.parse("2026-11-18T10:00:00Z"))
                .executeUpdate();
    }

    @Test
    void getOrCreate_isIdempotent_returnsTheSameVisitOnSecondCall() {
        AircraftVisit first = aircraftVisitService.getOrCreate(flightLegId);
        AircraftVisit second = aircraftVisitService.getOrCreate(flightLegId);

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(aircraftVisitRepository.findByTenantIdAndFlightLegId(TENANT, flightLegId)).isPresent();
    }

    @Test
    void getOrCreate_snapshotsCurrentFlightFields() {
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);

        assertThat(visit.getOriginTerminalSnapshot()).isEqualTo("T1");
        assertThat(visit.getScheduledOnBlockSnapshot()).isEqualTo(Instant.parse("2026-11-18T10:00:00Z"));
    }

    @Test
    void getOrCreate_unknownFlight_throwsNotFound() {
        assertThatThrownBy(() -> aircraftVisitService.getOrCreate(UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    @Test
    void needsImpactReview_falseWhenNothingHasChanged() {
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);
        com.aeroops.flights.FlightLeg flight = entityManager.find(com.aeroops.flights.FlightLeg.class, flightLegId);

        assertThat(aircraftVisitService.needsImpactReview(visit, flight)).isFalse();
    }

    @Test
    void needsImpactReview_trueAfterScheduledTimeChanges_andAcknowledgeClearsIt() {
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);

        entityManager.createNativeQuery("UPDATE flight_leg SET scheduled_on_block = ?1 WHERE id = ?2")
                .setParameter(1, Instant.parse("2026-11-18T11:30:00Z")).setParameter(2, flightLegId)
                .executeUpdate();
        entityManager.clear();

        com.aeroops.flights.FlightLeg changedFlight = entityManager.find(com.aeroops.flights.FlightLeg.class, flightLegId);
        AircraftVisit staleVisit = aircraftVisitRepository.findByTenantIdAndFlightLegId(TENANT, flightLegId).orElseThrow();
        assertThat(aircraftVisitService.needsImpactReview(staleVisit, changedFlight)).isTrue();

        aircraftVisitService.acknowledge(visit.getId());
        // flush before clear: clear() detaches managed entities without writing pending
        // changes, so the re-fetch below would otherwise still see the pre-acknowledge
        // snapshot and this assertion would wrongly fail.
        entityManager.flush();
        entityManager.clear();
        AircraftVisit acknowledged = aircraftVisitRepository.findByTenantIdAndFlightLegId(TENANT, flightLegId).orElseThrow();
        assertThat(aircraftVisitService.needsImpactReview(acknowledged, changedFlight)).isFalse();
    }

    @Test
    void generateRequirements_noMatchingWorkAreaInstance_skipsWithoutInventingOne() {
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);
        UUID masterId = seedWorkAreaMaster("RAMP-VRS-TEST");
        seedRequirementTemplate(masterId, "GENERIC", "ARRIVAL");
        // Deliberately no work_area_instance seeded for this master/terminal.

        GenerateRequirementsResult result = visitResourceService.generateRequirements(visit.getId(), "GENERIC", "ARRIVAL");

        assertThat(result.created()).isEmpty();
        assertThat(result.skippedTemplates()).hasSize(1);
        assertThat(requirementRepository.findByTenantIdAndVisitId(TENANT, visit.getId())).isEmpty();
    }

    @Test
    void generateRequirements_terminalMatch_createsRequirementAnchoredToScheduledOnBlock() {
        AircraftVisit visit = aircraftVisitService.getOrCreate(flightLegId);
        UUID masterId = seedWorkAreaMaster("RAMP-VRS-TEST-2");
        UUID instanceId = seedWorkAreaInstance(masterId, "T1");
        seedRequirementTemplate(masterId, "GENERIC", "ARRIVAL");

        GenerateRequirementsResult result = visitResourceService.generateRequirements(visit.getId(), "GENERIC", "ARRIVAL");

        assertThat(result.skippedTemplates()).isEmpty();
        assertThat(result.created()).hasSize(1);
        Requirement requirement = result.created().get(0);
        assertThat(requirement.getWorkAreaInstanceId()).isEqualTo(instanceId);
        assertThat(requirement.getQuantity()).isEqualTo(4);
        assertThat(requirement.getWindowStart()).isEqualTo(Instant.parse("2026-11-18T10:00:00Z"));
        assertThat(requirement.getWindowEnd()).isEqualTo(Instant.parse("2026-11-18T10:30:00Z"));
    }

    private UUID seedWorkAreaMaster(String sourceCode) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_master (id, source_code, display_label, description_status, active) " +
                        "VALUES (?1, ?2, 'Ramp (test)', 'UNVERIFIED', true)")
                .setParameter(1, id).setParameter(2, sourceCode).executeUpdate();
        return id;
    }

    private UUID seedWorkAreaInstance(UUID masterId, String terminal) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_instance (id, tenant_id, master_id, scope, terminal, active) " +
                        "VALUES (?1, ?2, ?3, 'TERMINAL', ?4, true)")
                .setParameter(1, id).setParameter(2, TENANT).setParameter(3, masterId).setParameter(4, terminal)
                .executeUpdate();
        return id;
    }

    private void seedRequirementTemplate(UUID masterId, String aircraftCategory, String serviceType) {
        entityManager.createNativeQuery(
                "INSERT INTO requirement_template (id, tenant_id, aircraft_category, service_type, work_area_master_id, " +
                        "role_or_type, quantity, offset_minutes_from_on_block, duration_minutes, template_version, demo_fixture) " +
                        "VALUES (?1, ?2, ?3, ?4, ?5, 'RAMP_AGENT', 4, 0, 30, 1, true)")
                .setParameter(1, UUID.randomUUID()).setParameter(2, TENANT).setParameter(3, aircraftCategory)
                .setParameter(4, serviceType).setParameter(5, masterId)
                .executeUpdate();
    }
}
