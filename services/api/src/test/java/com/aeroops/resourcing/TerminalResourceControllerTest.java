package com.aeroops.resourcing;

import com.aeroops.config.TestJwtDecoderConfig;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers {@code GET /v1/terminals/{terminal}/resource-summary}, previously untested at the
 * HTTP level, including {@code visitsByWorkArea} — the drill-down data behind the Terminal
 * Resource Dashboard's per-terminal work-area dropdown (one row per visit/role in that work
 * area, never summed across roles).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class TerminalResourceControllerTest {

    private static final String TENANT = "terminal-resource-controller-test";
    private static final LocalDate SERVICE_DATE = LocalDate.of(2026, 11, 18);

    @Autowired
    private MockMvc mockMvc;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID workAreaInstanceId;
    private UUID flightLegId;
    private UUID resourceId;

    @BeforeEach
    void seedTenantFlightVisitRequirementAndAllocation() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT).executeUpdate();

        UUID masterId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_master (id, source_code, display_label, description_status, active) " +
                        "VALUES (?1, 'RAMP-TRC-TEST', 'Ramp (terminal controller test)', 'UNVERIFIED', true)")
                .setParameter(1, masterId).executeUpdate();

        workAreaInstanceId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_instance (id, tenant_id, master_id, scope, terminal, active) " +
                        "VALUES (?1, ?2, ?3, 'TERMINAL', 'T1', true)")
                .setParameter(1, workAreaInstanceId).setParameter(2, TENANT).setParameter(3, masterId)
                .executeUpdate();

        flightLegId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, origin_terminal, lifecycle, version) " +
                        "VALUES (?1, ?2, 'TRC-EXT-1', 'SIMULATOR', 'SA', 'SA0000', ?3, 'CPT', 'JNB', 'T1', 'ON_BLOCK', 0)")
                .setParameter(1, flightLegId).setParameter(2, TENANT).setParameter(3, SERVICE_DATE).executeUpdate();

        UUID visitId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO aircraft_visit (id, tenant_id, flight_leg_id, lifecycle) VALUES (?1, ?2, ?3, 'OPEN')")
                .setParameter(1, visitId).setParameter(2, TENANT).setParameter(3, flightLegId).executeUpdate();

        // Centered on the real "now" at test-execution time (not a fixed hour on
        // SERVICE_DATE), since the controller scores at Instant.now() internally and isn't
        // injectable — SERVICE_DATE only needs to match the flight's calendar service_date
        // and the summary endpoint's "date" query param, not the window's time-of-day.
        Instant windowStart = Instant.now().minusSeconds(300);
        UUID requirementId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO requirement (id, tenant_id, visit_id, work_area_instance_id, role_or_type, quantity, " +
                        "window_start, window_end) VALUES (?1, ?2, ?3, ?4, 'RAMP_AGENT', 4, ?5, ?6)")
                .setParameter(1, requirementId).setParameter(2, TENANT).setParameter(3, visitId)
                .setParameter(4, workAreaInstanceId).setParameter(5, windowStart)
                .setParameter(6, windowStart.plusSeconds(1800)).executeUpdate();

        resourceId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO resource (id, tenant_id, kind, role_or_type, display_name, active) " +
                        "VALUES (?1, ?2, 'PERSON', 'RAMP_AGENT', 'TRC Test Agent', true)")
                .setParameter(1, resourceId).setParameter(2, TENANT).executeUpdate();

        UUID allocationId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO allocation (id, tenant_id, visit_id, requirement_id, work_area_instance_id, mode, " +
                        "resource_id, window_start, window_end, service_location, status, version) " +
                        "VALUES (?1, ?2, ?3, ?4, ?5, 'NAMED', ?6, ?7, ?8, 'AT_STAND', 'APPROVED', 0)")
                .setParameter(1, allocationId).setParameter(2, TENANT).setParameter(3, visitId)
                .setParameter(4, requirementId).setParameter(5, workAreaInstanceId).setParameter(6, resourceId)
                .setParameter(7, windowStart).setParameter(8, windowStart.plusSeconds(1800)).executeUpdate();
    }

    @Test
    void summary_includesWorkAreaMetricsAndVisitDrillDown() throws Exception {
        mockMvc.perform(get("/v1/terminals/{terminal}/resource-summary", "T1")
                        .param("date", SERVICE_DATE.toString())
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.byWorkArea[0].required").value(4))
                .andExpect(jsonPath("$.byWorkArea[0].assigned").value(1))
                .andExpect(jsonPath("$.byWorkArea[0].shortfall").value(3))
                .andExpect(jsonPath("$.visitsByWorkArea['" + workAreaInstanceId + "'][0].flightLegId").value(flightLegId.toString()))
                .andExpect(jsonPath("$.visitsByWorkArea['" + workAreaInstanceId + "'][0].roleOrType").value("RAMP_AGENT"))
                .andExpect(jsonPath("$.visitsByWorkArea['" + workAreaInstanceId + "'][0].assigned").value(1));
    }

    @Test
    void summary_otherTerminal_returnsNoMatchingVisitsOrWorkAreas() throws Exception {
        mockMvc.perform(get("/v1/terminals/{terminal}/resource-summary", "T-UNUSED")
                        .param("date", SERVICE_DATE.toString())
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.byWorkArea").isEmpty())
                .andExpect(jsonPath("$.visitsByWorkArea").isEmpty());
    }
}
