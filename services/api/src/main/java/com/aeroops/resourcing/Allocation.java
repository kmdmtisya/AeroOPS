package com.aeroops.resourcing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * A named-person/equipment or pooled-quantity commitment to a work area for a visit, over a
 * planned window. Behavior lives on the entity (propose/approve/accept/.../cancel), same
 * pattern as {@link com.aeroops.incidents.Incident#assign}/{@code resolve} — but unlike
 * Incident, every transition here is guarded, since spec §5 explicitly requires
 * "State transitions must be validated server-side." {@code version} is this codebase's
 * second use of optimistic locking (after {@code flight_leg.version}) — added deliberately
 * because two different actors concurrently transitioning (e.g. approve vs. cancel) or
 * recording actual deployment against the SAME allocation row is a real, specific risk here.
 */
@Entity
@Table(name = "allocation")
public class Allocation {

    public static final String MODE_NAMED = "NAMED";
    public static final String MODE_POOL = "POOL";

    public static final String LOCATION_AT_STAND = "AT_STAND";
    public static final String LOCATION_AT_GATE = "AT_GATE";
    public static final String LOCATION_TERMINAL = "TERMINAL";
    public static final String LOCATION_CENTRALIZED = "CENTRALIZED";
    public static final String LOCATION_OFF_AIRPORT = "OFF_AIRPORT";

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PROPOSED = "PROPOSED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_PAUSED = "PAUSED";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_NO_SHOW = "NO_SHOW";

    /** Statuses that occupy the resource/pool for CONFLICT/CAPACITY checks — a DRAFT,
     * COMPLETED, CANCELLED or NO_SHOW allocation never blocks a new proposal (COMPLETED work
     * is over, so it can't collide with a future request). Deliberately narrower than
     * {@link #REPORTING_STATUSES}: whether an allocation still needs to be defended against
     * a new overlapping proposal is a different question from whether it should count toward
     * "assigned at time t" for historical reporting — see that field's own comment. */
    public static final java.util.Set<String> OCCUPYING_STATUSES = java.util.Set.of(
            STATUS_PROPOSED, STATUS_APPROVED, STATUS_ACCEPTED, STATUS_IN_PROGRESS, STATUS_PAUSED);

    /** Statuses that count toward required/assigned/actual REPORTING at a given instant t —
     * includes COMPLETED, because "was this resource assigned during its window" is a
     * historical fact a later COMPLETED status doesn't erase (only CANCELLED/NO_SHOW/DRAFT
     * mean the commitment never actually happened). Used by AllocationMetricsService, never
     * by the conflict/capacity checks in AllocationService (those use OCCUPYING_STATUSES). */
    public static final java.util.Set<String> REPORTING_STATUSES = java.util.Set.of(
            STATUS_PROPOSED, STATUS_APPROVED, STATUS_ACCEPTED, STATUS_IN_PROGRESS, STATUS_PAUSED, STATUS_COMPLETED);

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "visit_id", nullable = false)
    private UUID visitId;

    @Column(name = "requirement_id")
    private UUID requirementId;

    @Column(name = "work_area_instance_id", nullable = false)
    private UUID workAreaInstanceId;

    @Column(nullable = false)
    private String mode;

    @Column(name = "resource_id")
    private UUID resourceId;

    @Column(name = "pool_id")
    private UUID poolId;

    @Column(name = "pool_quantity")
    private Integer poolQuantity;

    @Column(name = "fulfills_pool_allocation_id")
    private UUID fulfillsPoolAllocationId;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "window_end", nullable = false)
    private Instant windowEnd;

    @Column(name = "service_location", nullable = false)
    private String serviceLocation;

    @Column(nullable = false)
    private String status;

    private String owner;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @Version
    private long version;

    protected Allocation() {
        // JPA
    }

    private Allocation(UUID id, String tenantId, UUID visitId, UUID requirementId, UUID workAreaInstanceId,
                        String mode, UUID resourceId, UUID poolId, Integer poolQuantity,
                        Instant windowStart, Instant windowEnd, String serviceLocation) {
        this.id = id;
        this.tenantId = tenantId;
        this.visitId = visitId;
        this.requirementId = requirementId;
        this.workAreaInstanceId = workAreaInstanceId;
        this.mode = mode;
        this.resourceId = resourceId;
        this.poolId = poolId;
        this.poolQuantity = poolQuantity;
        this.windowStart = windowStart;
        this.windowEnd = windowEnd;
        this.serviceLocation = serviceLocation;
        this.status = STATUS_PROPOSED;
    }

    public static Allocation proposeNamed(String tenantId, UUID visitId, UUID requirementId,
                                           UUID workAreaInstanceId, UUID resourceId,
                                           Instant windowStart, Instant windowEnd, String serviceLocation) {
        return new Allocation(UUID.randomUUID(), tenantId, visitId, requirementId, workAreaInstanceId,
                MODE_NAMED, resourceId, null, null, windowStart, windowEnd, serviceLocation);
    }

    /** Same as {@link #proposeNamed}, but marks this named allocation as replacing one unit
     * of an existing POOL allocation's reserved quantity — see
     * {@code fulfills_pool_allocation_id}'s migration comment. */
    public static Allocation proposeNamedFulfillingPool(String tenantId, UUID visitId, UUID requirementId,
                                                          UUID workAreaInstanceId, UUID resourceId,
                                                          Instant windowStart, Instant windowEnd,
                                                          String serviceLocation, UUID fulfillsPoolAllocationId) {
        Allocation allocation = proposeNamed(tenantId, visitId, requirementId, workAreaInstanceId, resourceId,
                windowStart, windowEnd, serviceLocation);
        allocation.fulfillsPoolAllocationId = fulfillsPoolAllocationId;
        return allocation;
    }

    public static Allocation proposePool(String tenantId, UUID visitId, UUID requirementId,
                                          UUID workAreaInstanceId, UUID poolId, int poolQuantity,
                                          Instant windowStart, Instant windowEnd, String serviceLocation) {
        return new Allocation(UUID.randomUUID(), tenantId, visitId, requirementId, workAreaInstanceId,
                MODE_POOL, null, poolId, poolQuantity, windowStart, windowEnd, serviceLocation);
    }

    public void approve(String approvedBy) {
        requireStatus(STATUS_PROPOSED, "approve");
        this.status = STATUS_APPROVED;
        this.owner = approvedBy;
    }

    public void accept() {
        requireStatus(STATUS_APPROVED, "accept");
        this.status = STATUS_ACCEPTED;
    }

    public void start() {
        requireStatus(STATUS_ACCEPTED, "start");
        this.status = STATUS_IN_PROGRESS;
    }

    public void pause() {
        requireStatus(STATUS_IN_PROGRESS, "pause");
        this.status = STATUS_PAUSED;
    }

    public void resume() {
        requireStatus(STATUS_PAUSED, "resume");
        this.status = STATUS_IN_PROGRESS;
    }

    public void complete() {
        if (!STATUS_IN_PROGRESS.equals(status) && !STATUS_PAUSED.equals(status)) {
            throw new InvalidAllocationStateException(status, "complete");
        }
        this.status = STATUS_COMPLETED;
    }

    public void cancel(String reason) {
        if (STATUS_COMPLETED.equals(status) || STATUS_CANCELLED.equals(status) || STATUS_NO_SHOW.equals(status)) {
            throw new InvalidAllocationStateException(status, "cancel");
        }
        this.status = STATUS_CANCELLED;
        this.cancelReason = reason;
    }

    public void noShow() {
        if (!STATUS_APPROVED.equals(status) && !STATUS_ACCEPTED.equals(status)) {
            throw new InvalidAllocationStateException(status, "mark no-show");
        }
        this.status = STATUS_NO_SHOW;
    }

    private void requireStatus(String required, String action) {
        if (!required.equals(status)) {
            throw new InvalidAllocationStateException(status, action);
        }
    }

    public boolean isPooled() {
        return MODE_POOL.equals(mode);
    }

    public boolean occupiesCapacity() {
        return OCCUPYING_STATUSES.contains(status);
    }

    public boolean countsForReporting() {
        return REPORTING_STATUSES.contains(status);
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getVisitId() {
        return visitId;
    }

    public UUID getRequirementId() {
        return requirementId;
    }

    public UUID getWorkAreaInstanceId() {
        return workAreaInstanceId;
    }

    public String getMode() {
        return mode;
    }

    public UUID getResourceId() {
        return resourceId;
    }

    public UUID getPoolId() {
        return poolId;
    }

    public Integer getPoolQuantity() {
        return poolQuantity;
    }

    public UUID getFulfillsPoolAllocationId() {
        return fulfillsPoolAllocationId;
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    public Instant getWindowEnd() {
        return windowEnd;
    }

    public String getServiceLocation() {
        return serviceLocation;
    }

    public String getStatus() {
        return status;
    }

    public String getOwner() {
        return owner;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public long getVersion() {
        return version;
    }
}
