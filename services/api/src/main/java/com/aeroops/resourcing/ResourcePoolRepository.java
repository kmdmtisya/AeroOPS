package com.aeroops.resourcing;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResourcePoolRepository extends JpaRepository<ResourcePool, UUID> {

    Optional<ResourcePool> findByIdAndTenantId(UUID id, String tenantId);

    List<ResourcePool> findByTenantId(String tenantId);

    List<ResourcePool> findByTenantIdAndWorkAreaInstanceId(String tenantId, UUID workAreaInstanceId);

    /** See {@link ResourceRepository#lockForUpdate} — same reasoning, applied to pool
     * capacity checks instead of named-resource exclusivity. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ResourcePool p where p.id = :id and p.tenantId = :tenantId")
    Optional<ResourcePool> lockForUpdate(@Param("id") UUID id, @Param("tenantId") String tenantId);
}
