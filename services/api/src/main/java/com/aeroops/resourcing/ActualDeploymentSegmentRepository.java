package com.aeroops.resourcing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ActualDeploymentSegmentRepository extends JpaRepository<ActualDeploymentSegment, UUID> {

    List<ActualDeploymentSegment> findByTenantIdAndAllocationId(String tenantId, UUID allocationId);

    List<ActualDeploymentSegment> findByTenantIdAndAllocationIdIn(String tenantId, List<UUID> allocationIds);
}
