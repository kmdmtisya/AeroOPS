package com.aeroops.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * TEMPORARY, DEV-ONLY: when active, every request is treated as already authenticated —
 * no Keycloak login, no bearer token required. Fabricates a synthetic {@link Jwt} with the
 * configured tenant/actor/role claims, in the exact shape {@link com.aeroops.tenancy.TenantFilter}
 * already expects (so that filter — the actual tenant-isolation enforcement — runs completely
 * unmodified downstream of this one; this bypass only answers "who is the caller," never "is
 * this caller allowed to see this tenant's data").
 *
 * <p>Only ever registered by {@link SecurityConfig} when both the "dev" Spring profile is
 * active and {@link DevAuthBypassProperties#isEnabled()} is true — never reachable in any
 * other profile regardless of configuration. See that properties class's javadoc for the
 * re-enable-real-login tracking note.
 */
public class DevAuthBypassFilter extends OncePerRequestFilter {

    private final DevAuthBypassProperties properties;

    public DevAuthBypassFilter(DevAuthBypassProperties properties) {
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Instant now = Instant.now();
        Jwt fakeJwt = Jwt.withTokenValue("dev-auth-bypass")
                .header("alg", "none")
                .claim("tenant_id", properties.getTenantId())
                .claim("preferred_username", properties.getActor())
                .claim("realm_access", Map.of("roles", List.of(properties.getRole())))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600))
                .build();

        List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority(
                "ROLE_" + properties.getRole().toUpperCase(Locale.ROOT).replace('-', '_')));

        AbstractAuthenticationToken authentication = new JwtAuthenticationToken(fakeJwt, authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        filterChain.doFilter(request, response);
    }
}
