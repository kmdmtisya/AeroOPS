package com.aeroops.resourcing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RequirementTemplateRepository extends JpaRepository<RequirementTemplate, UUID> {

    List<RequirementTemplate> findByTenantIdAndAircraftCategoryAndServiceType(
            String tenantId, String aircraftCategory, String serviceType);

    List<RequirementTemplate> findByTenantId(String tenantId);
}
