package com.aeroops.resourcing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AllocationRepository extends JpaRepository<Allocation, UUID> {

    Optional<Allocation> findByIdAndTenantId(UUID id, String tenantId);

    List<Allocation> findByTenantIdAndVisitId(String tenantId, UUID visitId);

    List<Allocation> findByTenantIdAndVisitIdIn(String tenantId, List<UUID> visitIds);

    /** Range-overlap check for one NAMED resource's occupying allocations — same style as
     * {@code StandAssignmentRepository.findOverlapping}. Must be called only after the
     * caller has taken {@code ResourceRepository.lockForUpdate} on {@code resourceId} in the
     * same transaction, or this check races. */
    @Query(value = "SELECT * FROM allocation WHERE tenant_id = :tenantId AND resource_id = :resourceId " +
            "AND status IN ('PROPOSED','APPROVED','ACCEPTED','IN_PROGRESS','PAUSED') " +
            "AND window_start < :windowEnd AND window_end > :windowStart",
            nativeQuery = true)
    List<Allocation> findOverlappingForResource(@Param("tenantId") String tenantId,
                                                 @Param("resourceId") UUID resourceId,
                                                 @Param("windowStart") Instant windowStart,
                                                 @Param("windowEnd") Instant windowEnd);

    /** Sum of pool quantity reserved by occupying allocations overlapping the window — must
     * be called only after the caller has taken {@code ResourcePoolRepository.lockForUpdate}
     * on {@code poolId} in the same transaction. */
    @Query(value = "SELECT COALESCE(SUM(pool_quantity), 0) FROM allocation WHERE tenant_id = :tenantId " +
            "AND pool_id = :poolId AND status IN ('PROPOSED','APPROVED','ACCEPTED','IN_PROGRESS','PAUSED') " +
            "AND window_start < :windowEnd AND window_end > :windowStart",
            nativeQuery = true)
    int sumReservedPoolQuantity(@Param("tenantId") String tenantId, @Param("poolId") UUID poolId,
                                 @Param("windowStart") Instant windowStart, @Param("windowEnd") Instant windowEnd);
}
