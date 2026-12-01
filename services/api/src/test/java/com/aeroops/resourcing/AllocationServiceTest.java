package com.aeroops.resourcing;

import com.aeroops.config.TestJwtDecoderConfig;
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
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Covers acceptance scenarios 7 (pool capacity) and 12's qualification-expiry case, which
 * need real persistence (pessimistic locking, qualification lookups) rather than pure
 * in-memory objects — see AllocationMetricsServiceTest for the pure-calculation scenarios
 * and AllocationConcurrencyTest for scenario 6's true-concurrency proof.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class AllocationServiceTest {

    private static final String TENANT = "allocation-service-test-tenant";

    @Autowired
    private AllocationService allocationService;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID workAreaInstanceId;
    private UUID visitId;

    @BeforeEach
    void seedTenantWorkAreaAndVisit() {
        TenantContext.set(TENANT);
        ActorContext.set("test");
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT).executeUpdate();

        UUID masterId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_master (id, source_code, display_label, description_status, active) " +
                        "VALUES (?1, 'RAMP-SVC-TEST', 'Ramp (service test)', 'UNVERIFIED', true)")
                .setParameter(1, masterId).executeUpdate();

        workAreaInstanceId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_instance (id, tenant_id, master_id, scope, terminal, active) " +
                        "VALUES (?1, ?2, ?3, 'TERMINAL', 'T1', true)")
                .setParameter(1, workAreaInstanceId).setParameter(2, TENANT).setParameter(3, masterId)
                .executeUpdate();

        UUID flightId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, lifecycle, version) " +
                        "VALUES (?1, ?2, 'SVC-EXT-1', 'SIMULATOR', 'SA', 'SA0000', ?3, 'CPT', 'JNB', 'SCHEDULED', 0)")
                .setParameter(1, flightId).setParameter(2, TENANT).setParameter(3, LocalDate.of(2026, 11, 18))
                .executeUpdate();

        visitId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO aircraft_visit (id, tenant_id, flight_leg_id, lifecycle) VALUES (?1, ?2, ?3, 'OPEN')")
                .setParameter(1, visitId).setParameter(2, TENANT).setParameter(3, flightId).executeUpdate();
    }

    @AfterEach
    void clearContext() {
        // Row cleanup is handled by this test class's @Transactional rollback — only the
        // ThreadLocal tenant/actor bindings need explicit clearing.
        TenantContext.clear();
        ActorContext.clear();
    }

    private UUID seedPool(int capacity) {
        UUID poolId = UUID.randomUUID();
        Instant now = Instant.now();
        entityManager.createNativeQuery(
                "INSERT INTO resource_pool (id, tenant_id, work_area_instance_id, role_or_type, capacity, " +
                        "availability_start, availability_end) VALUES (?1, ?2, ?3, 'RAMP_AGENT', ?4, ?5, ?6)")
                .setParameter(1, poolId).setParameter(2, TENANT).setParameter(3, workAreaInstanceId)
                .setParameter(4, capacity).setParameter(5, now.minusSeconds(3600)).setParameter(6, now.plusSeconds(360000))
                .executeUpdate();
        return poolId;
    }

    @Test
    void scenario7_poolOfFiveWithThreeOverlappingReservations_rejectsAFourthRequestForThree() {
        UUID poolId = seedPool(5);
        Instant start = Instant.now();
        Instant end = start.plusSeconds(1800);

        AllocationResult first = allocationService.propose(visitId,
                new ProposeAllocationRequest(null, workAreaInstanceId, Allocation.MODE_POOL, null, null,
                        poolId, 3, start, end, Allocation.LOCATION_AT_STAND));
        assertThat(first.conflict()).isFalse();

        AllocationResult second = allocationService.propose(visitId,
                new ProposeAllocationRequest(null, workAreaInstanceId, Allocation.MODE_POOL, null, null,
                        poolId, 3, start, end, Allocation.LOCATION_AT_STAND));

        assertThat(second.conflict()).isTrue();
        assertThat(second.conflictReason()).contains("capacity");
    }

    @Test
    void scenario7_exactlyAtCapacity_succeeds() {
        UUID poolId = seedPool(5);
        Instant start = Instant.now();
        Instant end = start.plusSeconds(1800);

        AllocationResult first = allocationService.propose(visitId,
                new ProposeAllocationRequest(null, workAreaInstanceId, Allocation.MODE_POOL, null, null,
                        poolId, 3, start, end, Allocation.LOCATION_AT_STAND));
        AllocationResult second = allocationService.propose(visitId,
                new ProposeAllocationRequest(null, workAreaInstanceId, Allocation.MODE_POOL, null, null,
                        poolId, 2, start, end, Allocation.LOCATION_AT_STAND));

        assertThat(first.conflict()).isFalse();
        assertThat(second.conflict()).isFalse();
    }

    @Test
    void scenario12_qualificationExpiredBeforeWindowEnd_throwsBadRequest() {
        UUID resourceId = UUID.randomUUID();
        Instant start = Instant.now();
        Instant end = start.plusSeconds(1800);
        entityManager.createNativeQuery(
                "INSERT INTO resource (id, tenant_id, kind, role_or_type, display_name, qualification_expiry, active) " +
                        "VALUES (?1, ?2, 'PERSON', 'RAMP_AGENT', 'Expiring Agent', ?3, true)")
                .setParameter(1, resourceId).setParameter(2, TENANT).setParameter(3, start.plusSeconds(600))
                .executeUpdate();

        assertThatThrownBy(() -> allocationService.propose(visitId,
                new ProposeAllocationRequest(null, workAreaInstanceId, Allocation.MODE_NAMED, resourceId, null,
                        null, null, start, end, Allocation.LOCATION_AT_STAND)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("qualification");
    }
}
