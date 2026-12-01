package com.aeroops.resourcing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RequirementRepository extends JpaRepository<Requirement, UUID> {

    List<Requirement> findByTenantIdAndVisitId(String tenantId, UUID visitId);

    List<Requirement> findByTenantIdAndVisitIdIn(String tenantId, List<UUID> visitIds);
}
