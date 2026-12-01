package com.aeroops.resourcing;

import java.time.Instant;
import java.util.UUID;

public record RequirementView(UUID id, UUID workAreaInstanceId, String roleOrType, int quantity,
                               Instant windowStart, Instant windowEnd, Integer templateVersion) {

    public static RequirementView from(Requirement requirement) {
        return new RequirementView(requirement.getId(), requirement.getWorkAreaInstanceId(),
                requirement.getRoleOrType(), requirement.getQuantity(), requirement.getWindowStart(),
                requirement.getWindowEnd(), requirement.getTemplateVersion());
    }
}
