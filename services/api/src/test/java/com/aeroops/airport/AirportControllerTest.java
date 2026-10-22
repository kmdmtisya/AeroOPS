package com.aeroops.airport;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves GET /v1/airport is tenant-scoped and correctly wired end-to-end, same shape as
 * RiskControllerTest. Backs the portal's header airport label and local-time clock.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestJwtDecoderConfig.class)
@Transactional
class AirportControllerTest {

    private static final String TENANT = "demo-airport-ac";

    @Autowired
    private MockMvc mockMvc;

    @PersistenceContext
    private EntityManager entityManager;

    @BeforeEach
    void seedTenant() {
        entityManager.createNativeQuery(
                "INSERT INTO airport_tenant (id, icao_code, iata_code, name, timezone, config_version) " +
                        "VALUES (?1, 'FACT', 'CPT', 'Demo Airport (Cape Town)', 'Africa/Johannesburg', 1)")
                .setParameter(1, TENANT)
                .executeUpdate();
    }

    @Test
    void getAirport_returnsCallersOwnTenant() throws Exception {
        mockMvc.perform(get("/v1/airport")
                        .with(jwt().jwt(builder -> builder.claim("tenant_id", TENANT))
                                .authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TENANT))
                .andExpect(jsonPath("$.icaoCode").value("FACT"))
                .andExpect(jsonPath("$.iataCode").value("CPT"))
                .andExpect(jsonPath("$.timezone").value("Africa/Johannesburg"));
    }
}
