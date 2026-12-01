package com.aeroops.resourcing;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResourceRepository extends JpaRepository<Resource, UUID> {

    Optional<Resource> findByIdAndTenantId(UUID id, String tenantId);

    List<Resource> findByTenantIdOrderByDisplayNameAsc(String tenantId);

    /**
     * Locks the resource row for the duration of the caller's transaction. AllocationService
     * takes this lock before checking for overlapping NAMED allocations and inserting a new
     * one, so two concurrent requests for the same resource/window are serialized by Postgres
     * (or H2 in tests) rather than racing — this is what makes acceptance scenario 6
     * ("only one succeeds") a real guarantee, not just an app-level best-effort check. See
     * V12__resourcing_allocation.sql's header comment for why this replaced a DB-level
     * EXCLUDE constraint.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resource r where r.id = :id and r.tenantId = :tenantId")
    Optional<Resource> lockForUpdate(@Param("id") UUID id, @Param("tenantId") String tenantId);
}
