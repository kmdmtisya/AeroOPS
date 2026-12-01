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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves acceptance scenario 6: two concurrent requests to assign the same person to two
 * exclusive, overlapping windows — only one succeeds, the other gets a conflict. Uses two
 * real transactions on two real threads (same TransactionTemplate/PlatformTransactionManager
 * technique as FlightLegConcurrencyTest), because this is specifically testing the
 * pessimistic row lock ({@code ResourceRepository.lockForUpdate}) taken inside
 * AllocationService.propose — a class-level @Transactional-per-test convention would put
 * both "concurrent" callers on the same connection/transaction and defeat the race (same
 * reasoning as that file's own javadoc).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
class AllocationConcurrencyTest {

    private static final String TENANT = "allocation-concurrency-tenant";

    @Autowired
    private AllocationService allocationService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID resourceId;
    private UUID workAreaInstanceId;
    private UUID visitIdA;
    private UUID visitIdB;

    @BeforeEach
    void seedTenantResourceAndTwoVisits() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            entityManager.createNativeQuery(
                    "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                    .setParameter(1, TENANT).executeUpdate();

            UUID masterId = UUID.randomUUID();
            entityManager.createNativeQuery(
                    "INSERT INTO work_area_master (id, source_code, display_label, description_status, active) " +
                            "VALUES (?1, 'RAMP-CONC-TEST', 'Ramp (concurrency test)', 'UNVERIFIED', true)")
                    .setParameter(1, masterId).executeUpdate();

            workAreaInstanceId = UUID.randomUUID();
            entityManager.createNativeQuery(
                    "INSERT INTO work_area_instance (id, tenant_id, master_id, scope, terminal, active) " +
                            "VALUES (?1, ?2, ?3, 'TERMINAL', 'T1', true)")
                    .setParameter(1, workAreaInstanceId).setParameter(2, TENANT).setParameter(3, masterId)
                    .executeUpdate();

            resourceId = UUID.randomUUID();
            entityManager.createNativeQuery(
                    "INSERT INTO resource (id, tenant_id, kind, role_or_type, display_name, active) " +
                            "VALUES (?1, ?2, 'PERSON', 'RAMP_AGENT', 'Concurrency Test Agent', true)")
                    .setParameter(1, resourceId).setParameter(2, TENANT).executeUpdate();

            UUID flightA = seedFlight("CONC-A");
            UUID flightB = seedFlight("CONC-B");
            visitIdA = seedVisit(flightA);
            visitIdB = seedVisit(flightB);
        });
    }

    private UUID seedFlight(String externalId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, lifecycle, version) " +
                        "VALUES (?1, ?2, ?3, 'SIMULATOR', 'SA', 'SA0000', ?4, 'CPT', 'JNB', 'SCHEDULED', 0)")
                .setParameter(1, id).setParameter(2, TENANT).setParameter(3, externalId)
                .setParameter(4, LocalDate.of(2026, 11, 18)).executeUpdate();
        return id;
    }

    private UUID seedVisit(UUID flightLegId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO aircraft_visit (id, tenant_id, flight_leg_id, lifecycle) VALUES (?1, ?2, ?3, 'OPEN')")
                .setParameter(1, id).setParameter(2, TENANT).setParameter(3, flightLegId).executeUpdate();
        return id;
    }

    @AfterEach
    void cleanUp() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            entityManager.createNativeQuery("DELETE FROM audit_event WHERE tenant_id = ?1").setParameter(1, TENANT).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM allocation WHERE tenant_id = ?1").setParameter(1, TENANT).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM aircraft_visit WHERE tenant_id = ?1").setParameter(1, TENANT).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM flight_leg WHERE tenant_id = ?1").setParameter(1, TENANT).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM resource WHERE tenant_id = ?1").setParameter(1, TENANT).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM work_area_instance WHERE tenant_id = ?1").setParameter(1, TENANT).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM airport_tenant WHERE id = ?1").setParameter(1, TENANT).executeUpdate();
        });
    }

    @Test
    void twoConcurrentProposalsForTheSameResourceOverlappingWindow_onlyOneSucceeds() throws Exception {
        Instant windowStart = Instant.now();
        Instant windowEnd = windowStart.plusSeconds(1800);

        CountDownLatch bothReady = new CountDownLatch(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<AllocationResult> racerA = racer(bothReady, visitIdA, windowStart, windowEnd);
            Callable<AllocationResult> racerB = racer(bothReady, visitIdB, windowStart, windowEnd);

            Future<AllocationResult> futureA = executor.submit(racerA);
            Future<AllocationResult> futureB = executor.submit(racerB);

            AllocationResult resultA = futureA.get(10, TimeUnit.SECONDS);
            AllocationResult resultB = futureB.get(10, TimeUnit.SECONDS);

            List<AllocationResult> results = List.of(resultA, resultB);
            long successCount = results.stream().filter(r -> !r.conflict()).count();
            long conflictCount = results.stream().filter(AllocationResult::conflict).count();

            assertThat(successCount).isEqualTo(1);
            assertThat(conflictCount).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private Callable<AllocationResult> racer(CountDownLatch bothReady, UUID visitId, Instant windowStart, Instant windowEnd) {
        ProposeAllocationRequest request = new ProposeAllocationRequest(null, workAreaInstanceId,
                Allocation.MODE_NAMED, resourceId, null, null, null, windowStart, windowEnd, Allocation.LOCATION_AT_STAND);
        return () -> {
            TenantContext.set(TENANT);
            ActorContext.set("concurrency-test");
            try {
                bothReady.countDown();
                bothReady.await(5, TimeUnit.SECONDS);
                return allocationService.propose(visitId, request);
            } finally {
                TenantContext.clear();
                ActorContext.clear();
            }
        };
    }
}
