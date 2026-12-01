package com.aeroops.workarea;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * A permitted resource role/skill/equipment-type/service-mode combination for one
 * {@link WorkAreaInstance} — used by allocation validation to reject an out-of-scope role
 * rather than silently accepting it (spec §6 "validate work-area instance activity...").
 */
@Entity
@Table(name = "work_area_capability")
public class WorkAreaCapability {

    public static final String KIND_PERSON = "PERSON";
    public static final String KIND_EQUIPMENT = "EQUIPMENT";

    @Id
    private UUID id;

    @Column(name = "instance_id", nullable = false)
    private UUID instanceId;

    @Column(name = "role_or_type", nullable = false)
    private String roleOrType;

    @Column(name = "resource_kind", nullable = false)
    private String resourceKind;

    @Column(name = "service_mode")
    private String serviceMode;

    protected WorkAreaCapability() {
        // JPA
    }

    private WorkAreaCapability(UUID id, UUID instanceId, String roleOrType, String resourceKind, String serviceMode) {
        this.id = id;
        this.instanceId = instanceId;
        this.roleOrType = roleOrType;
        this.resourceKind = resourceKind;
        this.serviceMode = serviceMode;
    }

    public static WorkAreaCapability create(UUID instanceId, String roleOrType, String resourceKind, String serviceMode) {
        return new WorkAreaCapability(UUID.randomUUID(), instanceId, roleOrType, resourceKind, serviceMode);
    }

    public UUID getId() {
        return id;
    }

    public UUID getInstanceId() {
        return instanceId;
    }

    public String getRoleOrType() {
        return roleOrType;
    }

    public String getResourceKind() {
        return resourceKind;
    }

    public String getServiceMode() {
        return serviceMode;
    }
}
