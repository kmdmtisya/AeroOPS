package com.aeroops.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * TEMPORARY, DEV-ONLY escape hatch so the web portal can be exercised without a working
 * Keycloak login (e.g. before the "keycloak" hosts-file entry is set up on a dev machine).
 * Disabled by default; only takes effect at all on the "dev" Spring profile (see
 * {@link DevAuthBypassFilter}) — setting {@code enabled: true} on any other profile has
 * no effect. Tracked for re-disabling in docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.6 —
 * must be turned back off (or simply removed) before anything resembling a real pilot,
 * since it skips real authentication entirely.
 */
@ConfigurationProperties(prefix = "aeroops.dev-auth-bypass")
public class DevAuthBypassProperties {

    private boolean enabled = false;
    private String tenantId = "demo-airport";
    private String actor = "demo.controller";
    private String role = "controller";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getActor() {
        return actor;
    }

    public void setActor(String actor) {
        this.actor = actor;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
