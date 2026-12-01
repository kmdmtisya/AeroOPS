package com.aeroops.resourcing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Homogeneous role/equipment capacity with time-bounded availability; a POOL allocation
 * draws from this instead of naming an individual {@link Resource}. */
@Entity
@Table(name = "resource_pool")
public class ResourcePool {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "work_area_instance_id", nullable = false)
    private UUID workAreaInstanceId;

    @Column(name = "role_or_type", nullable = false)
    private String roleOrType;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "availability_start", nullable = false)
    private Instant availabilityStart;

    @Column(name = "availability_end", nullable = false)
    private Instant availabilityEnd;

    protected ResourcePool() {
        // JPA
    }

    private ResourcePool(UUID id, String tenantId, UUID workAreaInstanceId, String roleOrType,
                          int capacity, Instant availabilityStart, Instant availabilityEnd) {
        this.id = id;
        this.tenantId = tenantId;
        this.workAreaInstanceId = workAreaInstanceId;
        this.roleOrType = roleOrType;
        this.capacity = capacity;
        this.availabilityStart = availabilityStart;
        this.availabilityEnd = availabilityEnd;
    }

    public static ResourcePool create(String tenantId, UUID workAreaInstanceId, String roleOrType,
                                       int capacity, Instant availabilityStart, Instant availabilityEnd) {
        return new ResourcePool(UUID.randomUUID(), tenantId, workAreaInstanceId, roleOrType,
                capacity, availabilityStart, availabilityEnd);
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getWorkAreaInstanceId() {
        return workAreaInstanceId;
    }

    public String getRoleOrType() {
        return roleOrType;
    }

    public int getCapacity() {
        return capacity;
    }

    public Instant getAvailabilityStart() {
        return availabilityStart;
    }

    public Instant getAvailabilityEnd() {
        return availabilityEnd;
    }
}
