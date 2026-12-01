package com.aeroops.resourcing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A versioned, explicitly-labelled example workload input — never presented as an official
 * staffing standard (spec §13, acceptance scenario 3: "This is an example, not a staffing
 * standard"). {@link #demoFixture} stays true until a local owner supplies a real source.
 */
@Entity
@Table(name = "requirement_template")
public class RequirementTemplate {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "aircraft_category", nullable = false)
    private String aircraftCategory;

    @Column(name = "service_type", nullable = false)
    private String serviceType;

    @Column(name = "work_area_master_id", nullable = false)
    private UUID workAreaMasterId;

    @Column(name = "role_or_type", nullable = false)
    private String roleOrType;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "offset_minutes_from_on_block", nullable = false)
    private int offsetMinutesFromOnBlock;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "template_version", nullable = false)
    private int templateVersion;

    @Column(name = "demo_fixture", nullable = false)
    private boolean demoFixture;

    protected RequirementTemplate() {
        // JPA
    }

    private RequirementTemplate(UUID id, String tenantId, String aircraftCategory, String serviceType,
                                 UUID workAreaMasterId, String roleOrType, int quantity,
                                 int offsetMinutesFromOnBlock, int durationMinutes, int templateVersion,
                                 boolean demoFixture) {
        this.id = id;
        this.tenantId = tenantId;
        this.aircraftCategory = aircraftCategory;
        this.serviceType = serviceType;
        this.workAreaMasterId = workAreaMasterId;
        this.roleOrType = roleOrType;
        this.quantity = quantity;
        this.offsetMinutesFromOnBlock = offsetMinutesFromOnBlock;
        this.durationMinutes = durationMinutes;
        this.templateVersion = templateVersion;
        this.demoFixture = demoFixture;
    }

    public static RequirementTemplate demoFixture(String tenantId, String aircraftCategory, String serviceType,
                                                    UUID workAreaMasterId, String roleOrType, int quantity,
                                                    int offsetMinutesFromOnBlock, int durationMinutes,
                                                    int templateVersion) {
        return new RequirementTemplate(UUID.randomUUID(), tenantId, aircraftCategory, serviceType,
                workAreaMasterId, roleOrType, quantity, offsetMinutesFromOnBlock, durationMinutes,
                templateVersion, true);
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getAircraftCategory() {
        return aircraftCategory;
    }

    public String getServiceType() {
        return serviceType;
    }

    public UUID getWorkAreaMasterId() {
        return workAreaMasterId;
    }

    public String getRoleOrType() {
        return roleOrType;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getOffsetMinutesFromOnBlock() {
        return offsetMinutesFromOnBlock;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public int getTemplateVersion() {
        return templateVersion;
    }

    public boolean isDemoFixture() {
        return demoFixture;
    }
}
