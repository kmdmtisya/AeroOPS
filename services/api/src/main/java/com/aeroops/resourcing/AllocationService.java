package com.aeroops.resourcing;

import com.aeroops.audit.AuditEvent;
import com.aeroops.audit.AuditEventRepository;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import com.aeroops.workarea.WorkAreaInstance;
import com.aeroops.workarea.WorkAreaInstanceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Proposes and transitions {@link Allocation}s. Concurrency correctness for exclusive
 * NAMED allocations and POOL capacity comes from pessimistic row locks taken here, inside
 * the same transaction as the overlap/capacity check and the insert — see
 * {@code ResourceRepository.lockForUpdate}/{@code ResourcePoolRepository.lockForUpdate} and
 * V12__resourcing_allocation.sql's header comment for why (H2 test compatibility ruled out a
 * Postgres EXCLUDE constraint). AllocationConcurrencyTest proves this holds under real
 * concurrent threads, not just sequential calls.
 */
@Service
public class AllocationService {

    private final AllocationRepository allocationRepository;
    private final AircraftVisitRepository aircraftVisitRepository;
    private final WorkAreaInstanceRepository workAreaInstanceRepository;
    private final ResourceRepository resourceRepository;
    private final ResourcePoolRepository resourcePoolRepository;
    private final ActualDeploymentSegmentRepository actualDeploymentSegmentRepository;
    private final AuditEventRepository auditEventRepository;

    public AllocationService(AllocationRepository allocationRepository,
                              AircraftVisitRepository aircraftVisitRepository,
                              WorkAreaInstanceRepository workAreaInstanceRepository,
                              ResourceRepository resourceRepository,
                              ResourcePoolRepository resourcePoolRepository,
                              ActualDeploymentSegmentRepository actualDeploymentSegmentRepository,
                              AuditEventRepository auditEventRepository) {
        this.allocationRepository = allocationRepository;
        this.aircraftVisitRepository = aircraftVisitRepository;
        this.workAreaInstanceRepository = workAreaInstanceRepository;
        this.resourceRepository = resourceRepository;
        this.resourcePoolRepository = resourcePoolRepository;
        this.actualDeploymentSegmentRepository = actualDeploymentSegmentRepository;
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional
    public AllocationResult propose(UUID visitId, ProposeAllocationRequest request) {
        String tenantId = TenantContext.get();
        aircraftVisitRepository.findByIdAndTenantId(visitId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Visit not found: " + visitId));
        WorkAreaInstance instance = workAreaInstanceRepository.findByIdAndTenantId(request.workAreaInstanceId(), tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Work-area instance not found: " + request.workAreaInstanceId()));
        if (!instance.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Work-area instance is not active");
        }
        if (!request.windowStart().isBefore(request.windowEnd())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "windowStart must be before windowEnd");
        }

        if (Allocation.MODE_NAMED.equals(request.mode())) {
            return proposeNamed(tenantId, visitId, request);
        }
        if (Allocation.MODE_POOL.equals(request.mode())) {
            return proposePool(tenantId, visitId, request);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "mode must be NAMED or POOL");
    }

    private AllocationResult proposeNamed(String tenantId, UUID visitId, ProposeAllocationRequest request) {
        // Pessimistic lock on the resource row FIRST, then check overlap, then insert — all
        // in this one transaction, so a second concurrent caller blocks here until the first
        // commits or rolls back, and re-checks overlap against the now-committed state.
        Resource resource = resourceRepository.lockForUpdate(request.resourceId(), tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource not found: " + request.resourceId()));
        if (!resource.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Resource is not active: " + request.resourceId());
        }
        if (!resource.isQualifiedAt(request.windowEnd())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Resource qualification expires before the end of the requested window");
        }

        List<Allocation> overlapping = allocationRepository.findOverlappingForResource(
                tenantId, request.resourceId(), request.windowStart(), request.windowEnd());
        if (!overlapping.isEmpty()) {
            return AllocationResult.conflict("Resource already allocated in an overlapping window", overlapping);
        }

        Allocation allocation = request.fulfillsPoolAllocationId() != null
                ? Allocation.proposeNamedFulfillingPool(tenantId, visitId, request.requirementId(),
                        request.workAreaInstanceId(), request.resourceId(), request.windowStart(), request.windowEnd(),
                        request.serviceLocation(), request.fulfillsPoolAllocationId())
                : Allocation.proposeNamed(tenantId, visitId, request.requirementId(), request.workAreaInstanceId(),
                        request.resourceId(), request.windowStart(), request.windowEnd(), request.serviceLocation());
        allocationRepository.save(allocation);
        audit(tenantId, "ALLOCATION_PROPOSED", allocation.getId(), null, "NAMED:" + request.resourceId());
        return AllocationResult.created(allocation);
    }

    private AllocationResult proposePool(String tenantId, UUID visitId, ProposeAllocationRequest request) {
        ResourcePool pool = resourcePoolRepository.lockForUpdate(request.poolId(), tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pool not found: " + request.poolId()));
        int requestedQuantity = request.poolQuantity() == null ? 0 : request.poolQuantity();
        if (requestedQuantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "poolQuantity must be positive");
        }
        if (request.windowStart().isBefore(pool.getAvailabilityStart()) || request.windowEnd().isAfter(pool.getAvailabilityEnd())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Requested window is outside the pool's availability");
        }

        int alreadyReserved = allocationRepository.sumReservedPoolQuantity(
                tenantId, request.poolId(), request.windowStart(), request.windowEnd());
        if (alreadyReserved + requestedQuantity > pool.getCapacity()) {
            return AllocationResult.conflict(
                    "Pool capacity exceeded: " + alreadyReserved + " already reserved of " + pool.getCapacity(), List.of());
        }

        Allocation allocation = Allocation.proposePool(tenantId, visitId, request.requirementId(),
                request.workAreaInstanceId(), request.poolId(), requestedQuantity,
                request.windowStart(), request.windowEnd(), request.serviceLocation());
        allocationRepository.save(allocation);
        audit(tenantId, "ALLOCATION_PROPOSED", allocation.getId(), null, "POOL:" + request.poolId() + ":" + requestedQuantity);
        return AllocationResult.created(allocation);
    }

    @Transactional
    public Allocation approve(UUID id, String approvedBy) {
        return transition(id, "ALLOCATION_APPROVED", a -> a.approve(approvedBy));
    }

    @Transactional
    public Allocation accept(UUID id) {
        return transition(id, "ALLOCATION_ACCEPTED", Allocation::accept);
    }

    @Transactional
    public Allocation start(UUID id) {
        return transition(id, "ALLOCATION_STARTED", Allocation::start);
    }

    @Transactional
    public Allocation pause(UUID id) {
        return transition(id, "ALLOCATION_PAUSED", Allocation::pause);
    }

    @Transactional
    public Allocation resume(UUID id) {
        return transition(id, "ALLOCATION_RESUMED", Allocation::resume);
    }

    @Transactional
    public Allocation complete(UUID id) {
        return transition(id, "ALLOCATION_COMPLETED", Allocation::complete);
    }

    @Transactional
    public Allocation cancel(UUID id, String reason) {
        return transition(id, "ALLOCATION_CANCELLED", a -> a.cancel(reason));
    }

    @Transactional
    public Allocation noShow(UUID id) {
        return transition(id, "ALLOCATION_NO_SHOW", Allocation::noShow);
    }

    private Allocation transition(UUID id, String auditAction, java.util.function.Consumer<Allocation> mutate) {
        String tenantId = TenantContext.get();
        Allocation allocation = getOwned(id, tenantId);
        String before = allocation.getStatus();
        try {
            mutate.accept(allocation);
        } catch (InvalidAllocationStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        audit(tenantId, auditAction, allocation.getId(), before, allocation.getStatus());
        return allocation;
    }

    @Transactional
    public ActualDeploymentSegment recordActualSegment(UUID allocationId, RecordActualSegmentRequest request) {
        String tenantId = TenantContext.get();
        Allocation allocation = getOwned(allocationId, tenantId);
        ActualDeploymentSegment segment = ActualDeploymentSegment.record(tenantId, allocationId,
                request.actualStart(), request.actualEnd(), request.confirmationSource(),
                request.serviceLocation(), request.standAssignmentId());
        actualDeploymentSegmentRepository.save(segment);
        audit(tenantId, "ACTUAL_SEGMENT_RECORDED", allocation.getId(), null,
                request.actualStart() + ".." + (request.actualEnd() == null ? "ongoing" : request.actualEnd()));
        return segment;
    }

    public Allocation getOwned(UUID id, String tenantId) {
        return allocationRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Allocation not found: " + id));
    }

    private void audit(String tenantId, String action, UUID allocationId, String beforeRef, String afterRef) {
        auditEventRepository.save(new AuditEvent(
                UUID.randomUUID(), tenantId, ActorContext.get(), action, "allocation:" + allocationId,
                beforeRef, afterRef, null, Instant.now()));
    }
}
