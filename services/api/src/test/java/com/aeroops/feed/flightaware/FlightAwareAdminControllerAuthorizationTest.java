package com.aeroops.feed.flightaware;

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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves the FlightAware admin endpoints are gated stricter than ordinary operational
 * mutations — tenant-admin only, not the controller/planner/tenant-admin set used elsewhere
 * — matching the Administration page's own tenant-admin-only gating and
 * {@code FlightAwareAdminController}'s own javadoc. Follows the same
 * jwt()/.authorities(...) pattern as {@code IncidentAuthorizationTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class FlightAwareAdminControllerAuthorizationTest {

    private static final String TENANT = "demo-airport";

    @Autowired
    private MockMvc mockMvc;

    @PersistenceContext
    private EntityManager entityManager;

    @BeforeEach
    void seedTenant() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, name, timezone, config_version) VALUES (?1, ?1, 'UTC', 1)")
                .setParameter(1, TENANT)
                .executeUpdate();
    }

    @Test
    void controllerRole_isForbiddenFromReadingStatus() throws Exception {
        mockMvc.perform(get("/v1/admin/flightaware/status")
                        .with(jwt()
                                .jwt(builder -> builder.claim("tenant_id", TENANT).claim("preferred_username", "demo.controller"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CONTROLLER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void controllerRole_isForbiddenFromTriggeringSync() throws Exception {
        mockMvc.perform(post("/v1/admin/flightaware/sync")
                        .with(jwt()
                                .jwt(builder -> builder.claim("tenant_id", TENANT).claim("preferred_username", "demo.controller"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CONTROLLER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantAdminRole_canReadStatus_withoutExposingAnApiKeyField() throws Exception {
        mockMvc.perform(get("/v1/admin/flightaware/status")
                        .with(jwt()
                                .jwt(builder -> builder.claim("tenant_id", TENANT).claim("preferred_username", "demo.tenantadmin"))
                                .authorities(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String body = result.getResponse().getContentAsString();
                    org.assertj.core.api.Assertions.assertThat(body).doesNotContain("apiKey", "api_key");
                });
    }

    @Test
    void tenantAdminRole_triggeringSync_withNoCredentials_returnsConflict_notAStackTrace() throws Exception {
        // Default test config has no FlightAware API key configured — the endpoint must
        // report this as a normal 409, never attempt a real network call.
        mockMvc.perform(post("/v1/admin/flightaware/sync")
                        .with(jwt()
                                .jwt(builder -> builder.claim("tenant_id", TENANT).claim("preferred_username", "demo.tenantadmin"))
                                .authorities(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))))
                .andExpect(status().isConflict());
    }
}
