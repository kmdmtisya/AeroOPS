package com.aeroops.config;

import com.aeroops.tenancy.TenantFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

/**
 * Every API request must carry a valid OIDC-issued JWT (Keycloak). There is no
 * anonymous or session-based access, and no endpoint accepts a client-supplied
 * tenant id: see {@link TenantFilter}. Role-based method security (@PreAuthorize) reads
 * authorities mapped from the JWT's realm_access.roles claim by {@link RealmRoleConverter} —
 * see that class for why the default converter (which reads scope/scp) doesn't work here.
 *
 * <p><strong>Dev-only exception:</strong> if {@code aeroops.dev-auth-bypass.enabled=true}
 * AND the "dev" Spring profile is active, real JWT authentication is skipped entirely in
 * favor of {@link DevAuthBypassFilter} — see that class and {@link DevAuthBypassProperties}.
 * Both conditions are checked here, not just one, so this can never activate outside dev
 * regardless of what a stray config value says. Tracked in
 * docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.6 to be turned back off once the portal's
 * real login flow (Keycloak + hosts-file entry) is confirmed working again.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(DevAuthBypassProperties.class)
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Value("${aeroops.tenant.claim}")
    private String tenantClaim;

    private final DevAuthBypassProperties devAuthBypassProperties;
    private final Environment environment;

    public SecurityConfig(DevAuthBypassProperties devAuthBypassProperties, Environment environment) {
        this.devAuthBypassProperties = devAuthBypassProperties;
        this.environment = environment;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        boolean devBypassActive = devAuthBypassProperties.isEnabled()
                && List.of(environment.getActiveProfiles()).contains("dev");

        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session
                .sessionCreationPolicy(org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                .anyRequest().authenticated());

        if (devBypassActive) {
            log.warn("aeroops.dev-auth-bypass is ENABLED — real Keycloak login is skipped for every " +
                    "request, authenticated as tenant='{}' actor='{}' role='{}'. Dev-only; never set this " +
                    "outside the 'dev' profile. See docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.6.",
                    devAuthBypassProperties.getTenantId(), devAuthBypassProperties.getActor(),
                    devAuthBypassProperties.getRole());
            // Must sit at the same position BearerTokenAuthenticationFilter would otherwise
            // occupy, since TenantFilter below is anchored addFilterAfter(...that class...)
            // regardless of which branch runs — the real oauth2ResourceServer() DSL call
            // registers BearerTokenAuthenticationFilter itself, giving TenantFilter a filter
            // to anchor to; the bypass branch never calls that DSL method, so without this
            // explicit placement TenantFilter's anchor filter wouldn't exist in the chain at
            // all and TenantFilter would silently never run (observed live: every request
            // failed with "No tenant bound to the current request").
            http.addFilterAt(new DevAuthBypassFilter(devAuthBypassProperties), BearerTokenAuthenticationFilter.class);
        } else {
            JwtAuthenticationConverter jwtAuthenticationConverter = new JwtAuthenticationConverter();
            jwtAuthenticationConverter.setJwtGrantedAuthoritiesConverter(new RealmRoleConverter());
            http.oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)));
        }

        http.addFilterAfter(new TenantFilter(tenantClaim), BearerTokenAuthenticationFilter.class);
        return http.build();
    }
}
