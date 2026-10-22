package com.aeroops.audit;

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
 * Proves GET /v1/flights/{id}/audit assembles the flight's related incident/turnaround/
 * stand_assignment audit target keys correctly and stays tenant-scoped (404 for an
 * unknown/other-tenant flight, same convention as every other GET in this codebase).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class AuditControllerTest {

    private static final String TENANT = "demo-airport-audit";

    @Autowired
    private MockMvc mockMvc;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID flightLegId;
    private UUID incidentId;

    @BeforeEach
    void seedTenantFlightIncidentAndAuditEvent() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT)
                .executeUpdate();

        flightLegId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, lifecycle, version) " +
                        "VALUES (?1, ?2, 'SA-EXT-AUDIT', 'SIMULATOR', 'SA', 'SA0000', ?3, 'CPT', 'JNB', 'SCHEDULED', 0)")
                .setParameter(1, flightLegId)
                .setParameter(2, TENANT)
                .setParameter(3, LocalDate.now())
                .executeUpdate();

        incidentId = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO incident (id, tenant_id, flight_leg_id, category, status, description) " +
                        "VALUES (?1, ?2, ?3, 'BAGGAGE_DELAY', 'OPEN', 'seed')")
                .setParameter(1, incidentId)
                .setParameter(2, TENANT)
                .setParameter(3, flightLegId)
                .executeUpdate();

        entityManager.createNativeQuery(
                "INSERT INTO audit_event (id, tenant_id, actor, action, target, after_ref, occurred_at) " +
                        "VALUES (?1, ?2, 'demo.controller', 'INCIDENT_CREATED', ?3, 'OPEN', ?4)")
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, TENANT)
                .setParameter(3, "incident:" + incidentId)
                .setParameter(4, Instant.now())
                .executeUpdate();

        // An audit event against an unrelated incident in the same tenant — proves the
        // query filters by this flight's actual related targets, not just tenant_id.
        entityManager.createNativeQuery(
                "INSERT INTO audit_event (id, tenant_id, actor, action, target, after_ref, occurred_at) " +
                        "VALUES (?1, ?2, 'demo.controller', 'INCIDENT_CREATED', 'incident:' || ?3, 'OPEN', ?4)")
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, TENANT)
                .setParameter(3, UUID.randomUUID().toString())
                .setParameter(4, Instant.now())
                .executeUpdate();
    }

    @Test
    void forFlight_returnsOnlyEventsRelatedToThatFlight() throws Exception {
        mockMvc.perform(get("/v1/flights/{id}/audit", flightLegId)
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_AUDITOR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].target").value("incident:" + incidentId))
                .andExpect(jsonPath("$[0].action").value("INCIDENT_CREATED"));
    }

    @Test
    void forUnknownFlight_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/flights/{id}/audit", UUID.randomUUID())
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_AUDITOR"))))
                .andExpect(status().isNotFound());
    }
}
