package com.aeroops.workarea;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A work-area master enabled at one terminal, as a shared/centralized instance, or as an
 * off-airport instance (e.g. city check-in) — {@link #scope} distinguishes these rather than
 * forcing every instance into a fictitious terminal (see spec §3).
 */
@Entity
@Table(name = "work_area_instance")
public class WorkAreaInstance {

    public static final String SCOPE_TERMINAL = "TERMINAL";
    public static final String SCOPE_SHARED = "SHARED";
    public static final String SCOPE_OFF_AIRPORT = "OFF_AIRPORT";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "master_id", nullable = false)
    private UUID masterId;

    @Column(nullable = false)
    private String scope;

    private String terminal;

    private String organization;

    @Column(name = "service_mode")
    private String serviceMode;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom;

    @Column(name = "effective_to")
    private Instant effectiveTo;

    protected WorkAreaInstance() {
        // JPA
    }

    private WorkAreaInstance(UUID id, String tenantId, UUID masterId, String scope, String terminal,
                              String organization, String serviceMode) {
        this.id = id;
        this.tenantId = tenantId;
        this.masterId = masterId;
        this.scope = scope;
        this.terminal = terminal;
        this.organization = organization;
        this.serviceMode = serviceMode;
        this.active = true;
        this.effectiveFrom = Instant.now();
    }

    public static WorkAreaInstance create(String tenantId, UUID masterId, String scope, String terminal,
                                           String organization, String serviceMode) {
        if (SCOPE_TERMINAL.equals(scope) && (terminal == null || terminal.isBlank())) {
            throw new IllegalArgumentException("TERMINAL-scoped work-area instance requires a terminal");
        }
        if (!SCOPE_TERMINAL.equals(scope)) {
            terminal = null;
        }
        return new WorkAreaInstance(UUID.randomUUID(), tenantId, masterId, scope, terminal, organization, serviceMode);
    }

    public void deactivate() {
        this.active = false;
        this.effectiveTo = Instant.now();
    }

    public void reactivate() {
        this.active = true;
        this.effectiveTo = null;
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getMasterId() {
        return masterId;
    }

    public String getScope() {
        return scope;
    }

    public String getTerminal() {
        return terminal;
    }

    public String getOrganization() {
        return organization;
    }

    public String getServiceMode() {
        return serviceMode;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }

    public Instant getEffectiveTo() {
        return effectiveTo;
    }
}
