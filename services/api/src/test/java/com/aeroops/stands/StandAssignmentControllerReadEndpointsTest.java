package com.aeroops.stands;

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
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers the three new read-only, tenant-scoped stand/flight endpoints added for the
 * web portal: GET /v1/stands (full stand list incl. vacant ones), GET /v1/stands/{id}/
 * assignments, and GET /v1/flights/{id}/stand-assignments. Same shape as
 * RiskControllerTest/AirportControllerTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class StandAssignmentControllerReadEndpointsTest {

    private static final String TENANT = "demo-airport-sacr";

    @Autowired
    private MockMvc mockMvc;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID standId;
    private UUID flightLegId;

    @BeforeEach
    void seedTenantStandFlightAndAssignment() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT)
                .executeUpdate();

        standId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO stand (id, tenant_id, code, terminal) VALUES (?1, ?2, 'A1', 'T1')")
                .setParameter(1, standId)
                .setParameter(2, TENANT)
                .executeUpdate();

        // A second, unoccupied stand — proves GET /v1/stands returns vacant stands too,
        // unlike GET /v1/stands/board which only ever returns occupied ones.
        entityManager.createNativeQuery(
                "INSERT INTO stand (id, tenant_id, code, terminal) VALUES (?1, ?2, 'B2', 'T1')")
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, TENANT)
                .executeUpdate();

        flightLegId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, lifecycle, version) " +
                        "VALUES (?1, ?2, 'SA-EXT-SACR', 'SIMULATOR', 'SA', 'SA0000', ?3, 'CPT', 'JNB', 'ON_BLOCK', 0)")
                .setParameter(1, flightLegId)
                .setParameter(2, TENANT)
                .setParameter(3, LocalDate.now())
                .executeUpdate();

        Instant start = Instant.now();
        Instant end = start.plus(1, ChronoUnit.HOURS);
        entityManager.createNativeQuery(
                "INSERT INTO stand_assignment (id, tenant_id, flight_id, stand_id, window_start, window_end, " +
                        "status, override) VALUES (?1, ?2, ?3, ?4, ?5, ?6, 'ACTIVE', false)")
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, TENANT)
                .setParameter(3, flightLegId)
                .setParameter(4, standId)
                .setParameter(5, start)
                .setParameter(6, end)
                .executeUpdate();
    }

    @Test
    void listStands_returnsAllTenantStands_includingVacantOnes() throws Exception {
        mockMvc.perform(get("/v1/stands")
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void assignmentsForStand_returnsAssignmentHistory() throws Exception {
        mockMvc.perform(get("/v1/stands/{id}/assignments", standId)
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].flightLegId").value(flightLegId.toString()));
    }

    @Test
    void assignmentsForUnknownStand_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/stands/{id}/assignments", UUID.randomUUID())
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void assignmentsForFlight_returnsAssignmentHistory() throws Exception {
        mockMvc.perform(get("/v1/flights/{id}/stand-assignments", flightLegId)
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].standId").value(standId.toString()));
    }
}
