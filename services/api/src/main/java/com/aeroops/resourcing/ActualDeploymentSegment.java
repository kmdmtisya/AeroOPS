package com.aeroops.resourcing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * The authoritative record for actual-use KPIs (staff-hours, actual on-duty count) — distinct
 * from {@link Allocation#getStatus()}, which only reflects workflow stage. A null
 * {@link #actualEnd} means the segment is still ongoing (provisional at the report's as-of
 * time); a null {@link #standAssignmentId} means the physical location couldn't be
 * attributed to one confirmed stand window (UNATTRIBUTED, never assumed) — see spec §5's
 * towing rule.
 */
@Entity
@Table(name = "actual_deployment_segment")
public class ActualDeploymentSegment {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "allocation_id", nullable = false)
    private UUID allocationId;

    @Column(name = "actual_start", nullable = false)
    private Instant actualStart;

    @Column(name = "actual_end")
    private Instant actualEnd;

    @Column(name = "confirmation_source", nullable = false)
    private String confirmationSource;

    @Column(name = "service_location", nullable = false)
    private String serviceLocation;

    @Column(name = "stand_assignment_id")
    private UUID standAssignmentId;

    @Version
    private long version;

    protected ActualDeploymentSegment() {
        // JPA
    }

    private ActualDeploymentSegment(UUID id, String tenantId, UUID allocationId, Instant actualStart,
                                     Instant actualEnd, String confirmationSource, String serviceLocation,
                                     UUID standAssignmentId) {
        this.id = id;
        this.tenantId = tenantId;
        this.allocationId = allocationId;
        this.actualStart = actualStart;
        this.actualEnd = actualEnd;
        this.confirmationSource = confirmationSource;
        this.serviceLocation = serviceLocation;
        this.standAssignmentId = standAssignmentId;
    }

    public static ActualDeploymentSegment record(String tenantId, UUID allocationId, Instant actualStart,
                                                  Instant actualEnd, String confirmationSource,
                                                  String serviceLocation, UUID standAssignmentId) {
        return new ActualDeploymentSegment(UUID.randomUUID(), tenantId, allocationId, actualStart, actualEnd,
                confirmationSource, serviceLocation, standAssignmentId);
    }

    public void close(Instant actualEnd) {
        this.actualEnd = actualEnd;
    }

    public boolean isOngoing() {
        return actualEnd == null;
    }

    public boolean isUnattributed() {
        return Allocation.LOCATION_AT_STAND.equals(serviceLocation) && standAssignmentId == null;
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getAllocationId() {
        return allocationId;
    }

    public Instant getActualStart() {
        return actualStart;
    }

    public Instant getActualEnd() {
        return actualEnd;
    }

    public String getConfirmationSource() {
        return confirmationSource;
    }

    public String getServiceLocation() {
        return serviceLocation;
    }

    public UUID getStandAssignmentId() {
        return standAssignmentId;
    }

    public long getVersion() {
        return version;
    }
}
