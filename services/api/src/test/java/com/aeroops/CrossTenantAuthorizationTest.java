package com.aeroops;

import com.aeroops.config.TestJwtDecoderConfig;
import com.aeroops.incidents.Incident;
import com.aeroops.incidents.IncidentRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves the Phase 5 Step 5.3 exit-gate claim (roadmap step 5.6): tenant A's token must
 * never read or mutate tenant B's real resources, at the full HTTP path — not just the
 * repository-level scoping already proven by FlightLegRepositoryTenantIsolationTest and
 * IncidentRepositoryTenantIsolationTest. Seeds two real tenants and issues every request
 * as tenant A against tenant B's actual resource ids, asserting 404 rather than a leak or
 * an unmapped-exception 500.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class CrossTenantAuthorizationTest {

    private static final String TENANT_A = "cross-tenant-a";
    private static final String TENANT_B = "cross-tenant-b";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IncidentRepository incidentRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID tenantBFlightId;
    private UUID tenantBIncidentId;
    private UUID tenantBStandId;
    private UUID tenantBPairingId;

    @BeforeEach
    void seedTwoTenantsWithResourcesOwnedByTenantB() {
        seedTenant(TENANT_A);
        seedTenant(TENANT_B);

        tenantBFlightId = seedFlight(TENANT_B, "XT-EXT-1");
        tenantBIncidentId = seedIncident(TENANT_B, tenantBFlightId);
        tenantBStandId = seedStand(TENANT_B);
        UUID tenantBOutboundFlightId = seedFlight(TENANT_B, "XT-EXT-2");
        tenantBPairingId = seedPairing(TENANT_B, tenantBFlightId, tenantBOutboundFlightId);
    }

    @Test
    void getFlight_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/flights/{id}", tenantBFlightId).with(tenantAViewer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getTurnaroundsForFlight_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/flights/{id}/turnarounds", tenantBFlightId).with(tenantAViewer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getRisk_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/flights/{id}/risk", tenantBFlightId).with(tenantAViewer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void assignIncident_asOtherTenant_returnsNotFound_andNeverMutatesTheIncident() throws Exception {
        mockMvc.perform(post("/v1/incidents/{id}/assign", tenantBIncidentId)
                        .with(tenantAController())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"owner\":\"someone\"}"))
                .andExpect(status().isNotFound());

        Incident stillOwnedByTenantB = incidentRepository.findByIdAndTenantId(tenantBIncidentId, TENANT_B)
                .orElseThrow();
        assertThat(stillOwnedByTenantB.getStatus()).isEqualTo(Incident.STATUS_OPEN);
        assertThat(stillOwnedByTenantB.getOwner()).isNull();
    }

    @Test
    void resolveIncident_asOtherTenant_returnsNotFound_andNeverMutatesTheIncident() throws Exception {
        mockMvc.perform(post("/v1/incidents/{id}/resolve", tenantBIncidentId).with(tenantAController()))
                .andExpect(status().isNotFound());

        Incident stillOwnedByTenantB = incidentRepository.findByIdAndTenantId(tenantBIncidentId, TENANT_B)
                .orElseThrow();
        assertThat(stillOwnedByTenantB.getStatus()).isEqualTo(Incident.STATUS_OPEN);
    }

    @Test
    void getFlightAudit_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/flights/{id}/audit", tenantBFlightId).with(tenantAViewer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getFlightStandAssignments_asOtherTenant_returnsNotFoundShapedEmptyList() throws Exception {
        // This endpoint (like GET /v1/flights/{id}/turnarounds would if it listed rather
        // than fetched-one) returns an empty list rather than 404 for an unknown id, since
        // "no assignments for this flight" and "flight not in my tenant" look identical at
        // this query shape — no row from another tenant is ever returned either way, which
        // is the actual isolation guarantee this test proves.
        mockMvc.perform(get("/v1/flights/{id}/stand-assignments", tenantBFlightId).with(tenantAViewer()))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void getStandAssignments_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/stands/{id}/assignments", tenantBStandId).with(tenantAViewer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void confirmTurnaroundPairing_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(post("/v1/turnaround-pairings/{id}/confirm", tenantBPairingId).with(tenantAController()))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectTurnaroundPairing_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(post("/v1/turnaround-pairings/{id}/reject", tenantBPairingId).with(tenantAController()))
                .andExpect(status().isNotFound());
    }

    @Test
    void unlinkTurnaroundPairing_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(post("/v1/turnaround-pairings/{id}/unlink", tenantBPairingId).with(tenantAController()))
                .andExpect(status().isNotFound());
    }

    @Test
    void listTurnaroundPairings_asOtherTenant_returnsNoRowsFromTenantB() throws Exception {
        mockMvc.perform(get("/v1/turnaround-pairings").with(tenantAViewer()))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void visitResources_asOtherTenant_returnsNotFound() throws Exception {
        mockMvc.perform(get("/v1/visits/{flightLegId}/resources", tenantBFlightId).with(tenantAViewer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void approveAllocation_asOtherTenant_returnsNotFound() throws Exception {
        UUID masterId = seedWorkAreaMaster();
        UUID instanceId = seedWorkAreaInstance(TENANT_B, masterId);
        UUID visitId = seedAircraftVisit(TENANT_B, tenantBFlightId);
        UUID allocationId = seedAllocation(TENANT_B, visitId, instanceId);

        mockMvc.perform(post("/v1/visits/allocations/{id}/approve", allocationId).with(tenantAController()))
                .andExpect(status().isNotFound());
    }

    @Test
    void flightOpsDashboard_asOtherTenant_neverCountsTenantBsFlights() throws Exception {
        // Tenant A has zero flights of its own, but tenant B (seeded in @BeforeEach) has
        // two. If tenant scoping on the new aggregate endpoint ever regressed to a global
        // query, sourceSystemsPresent would show tenant B's "SIMULATOR" entries even
        // though tenant A ingested nothing — tenant_id is always resolved from
        // TenantContext here, never a request param, same rule as every other controller.
        mockMvc.perform(get("/v1/dashboard/flight-ops")
                        .param("direction", "ALL")
                        .with(tenantAViewer()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.sourceSystemsPresent").isEmpty())
                .andExpect(jsonPath("$.kpis.scheduledArrivals").value(0))
                .andExpect(jsonPath("$.kpis.scheduledDepartures").value(0));
    }

    private RequestPostProcessor tenantAViewer() {
        return jwt().jwt(builder -> builder.claim("tenant_id", TENANT_A))
                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"));
    }

    private RequestPostProcessor tenantAController() {
        return jwt().jwt(builder -> builder.claim("tenant_id", TENANT_A).claim("preferred_username", "demo.controller"))
                .authorities(new SimpleGrantedAuthority("ROLE_CONTROLLER"));
    }

    private void seedTenant(String tenantId) {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, tenantId)
                .executeUpdate();
    }

    private UUID seedFlight(String tenantId, String externalId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO flight_leg (id, tenant_id, external_id, source_system, carrier, flight_number, " +
                        "service_date, origin, destination, lifecycle, version) " +
                        "VALUES (?1, ?2, ?3, 'SIMULATOR', 'SA', 'SA0000', ?4, 'CPT', 'JNB', 'SCHEDULED', 0)")
                .setParameter(1, id)
                .setParameter(2, tenantId)
                .setParameter(3, externalId)
                .setParameter(4, LocalDate.of(2026, 9, 29))
                .executeUpdate();
        return id;
    }

    private UUID seedStand(String tenantId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO stand (id, tenant_id, code, terminal) VALUES (?1, ?2, 'XT-A1', 'T1')")
                .setParameter(1, id)
                .setParameter(2, tenantId)
                .executeUpdate();
        return id;
    }

    private UUID seedPairing(String tenantId, UUID inboundFlightId, UUID outboundFlightId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO turnaround_pairing (id, tenant_id, inbound_flight_id, outbound_flight_id, " +
                        "aircraft_registration, airport_icao, status) " +
                        "VALUES (?1, ?2, ?3, ?4, 'XT-REG', 'XTST', 'PROPOSED')")
                .setParameter(1, id)
                .setParameter(2, tenantId)
                .setParameter(3, inboundFlightId)
                .setParameter(4, outboundFlightId)
                .executeUpdate();
        return id;
    }

    private UUID seedIncident(String tenantId, UUID flightLegId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO incident (id, tenant_id, flight_leg_id, category, status, description) " +
                        "VALUES (?1, ?2, ?3, 'BAGGAGE_DELAY', 'OPEN', 'seed')")
                .setParameter(1, id)
                .setParameter(2, tenantId)
                .setParameter(3, flightLegId)
                .executeUpdate();
        return id;
    }

    // --- Terminal Work Areas & Aircraft Resource Allocation (Phase 10) seed helpers ---

    private UUID seedWorkAreaMaster() {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_master (id, source_code, display_label, description_status, active) " +
                        "VALUES (?1, ?2, 'Ramp (xtenant-test)', 'UNVERIFIED', true)")
                .setParameter(1, id)
                .setParameter(2, "RAMP-XTEST-" + id)
                .executeUpdate();
        return id;
    }

    private UUID seedWorkAreaInstance(String tenantId, UUID masterId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO work_area_instance (id, tenant_id, master_id, scope, terminal, active) " +
                        "VALUES (?1, ?2, ?3, 'TERMINAL', 'T1', true)")
                .setParameter(1, id)
                .setParameter(2, tenantId)
                .setParameter(3, masterId)
                .executeUpdate();
        return id;
    }

    private UUID seedAircraftVisit(String tenantId, UUID flightLegId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(
                "INSERT INTO aircraft_visit (id, tenant_id, flight_leg_id, lifecycle) " +
                        "VALUES (?1, ?2, ?3, 'OPEN')")
                .setParameter(1, id)
                .setParameter(2, tenantId)
                .setParameter(3, flightLegId)
                .executeUpdate();
        return id;
    }

    private UUID seedAllocation(String tenantId, UUID visitId, UUID workAreaInstanceId) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        // resource_id deliberately left null (column is nullable) — this test only needs a
        // valid, owned allocation row to probe the approve endpoint's tenant scoping, not a
        // fully-wired named allocation. Window bounds are computed in Java and bound as
        // parameters (not SQL date arithmetic), matching this file's own convention.
        entityManager.createNativeQuery(
                "INSERT INTO allocation (id, tenant_id, visit_id, work_area_instance_id, mode, " +
                        "window_start, window_end, service_location, status, version) " +
                        "VALUES (?1, ?2, ?3, ?4, 'NAMED', ?5, ?6, 'AT_STAND', 'PROPOSED', 0)")
                .setParameter(1, id)
                .setParameter(2, tenantId)
                .setParameter(3, visitId)
                .setParameter(4, workAreaInstanceId)
                .setParameter(5, now)
                .setParameter(6, now.plusSeconds(1800))
                .executeUpdate();
        return id;
    }
}
