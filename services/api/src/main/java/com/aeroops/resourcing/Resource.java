package com.aeroops.resourcing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** A person or equipment identity. No JPA relationships anywhere in this codebase (see
 * existing entities) — homeWorkAreaInstanceId is a plain FK resolved via repository lookup. */
@Entity
@Table(name = "resource")
public class Resource {

    public static final String KIND_PERSON = "PERSON";
    public static final String KIND_EQUIPMENT = "EQUIPMENT";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(nullable = false)
    private String kind;

    private String organization;

    @Column(name = "role_or_type", nullable = false)
    private String roleOrType;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    private String qualifications;

    @Column(name = "qualification_expiry")
    private Instant qualificationExpiry;

    @Column(name = "home_work_area_instance_id")
    private UUID homeWorkAreaInstanceId;

    @Column(nullable = false)
    private boolean active;

    protected Resource() {
        // JPA
    }

    private Resource(UUID id, String tenantId, String kind, String organization, String roleOrType,
                      String displayName, String qualifications, Instant qualificationExpiry,
                      UUID homeWorkAreaInstanceId) {
        this.id = id;
        this.tenantId = tenantId;
        this.kind = kind;
        this.organization = organization;
        this.roleOrType = roleOrType;
        this.displayName = displayName;
        this.qualifications = qualifications;
        this.qualificationExpiry = qualificationExpiry;
        this.homeWorkAreaInstanceId = homeWorkAreaInstanceId;
        this.active = true;
    }

    public static Resource create(String tenantId, String kind, String organization, String roleOrType,
                                   String displayName, String qualifications, Instant qualificationExpiry,
                                   UUID homeWorkAreaInstanceId) {
        return new Resource(UUID.randomUUID(), tenantId, kind, organization, roleOrType, displayName,
                qualifications, qualificationExpiry, homeWorkAreaInstanceId);
    }

    /** Qualification validity is checked at service time (the instant the work actually
     * happens), never at proposal time only — spec §6. */
    public boolean isQualifiedAt(Instant when) {
        return qualificationExpiry == null || qualificationExpiry.isAfter(when);
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getKind() {
        return kind;
    }

    public String getOrganization() {
        return organization;
    }

    public String getRoleOrType() {
        return roleOrType;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getQualifications() {
        return qualifications;
    }

    public Instant getQualificationExpiry() {
        return qualificationExpiry;
    }

    public UUID getHomeWorkAreaInstanceId() {
        return homeWorkAreaInstanceId;
    }

    public boolean isActive() {
        return active;
    }
}
