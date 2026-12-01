package com.aeroops.resourcing;

import java.time.Instant;
import java.util.UUID;

public record AllocationView(UUID id, UUID visitId, UUID requirementId, UUID workAreaInstanceId, String roleOrType,
                              String mode, UUID resourceId, String resourceName, UUID poolId, Integer poolQuantity,
                              UUID fulfillsPoolAllocationId, Instant windowStart, Instant windowEnd,
                              String serviceLocation, String status, String owner, String cancelReason, long version) {

    public static AllocationView from(Allocation allocation, String roleOrType, String resourceName) {
        return new AllocationView(allocation.getId(), allocation.getVisitId(), allocation.getRequirementId(),
                allocation.getWorkAreaInstanceId(), roleOrType, allocation.getMode(), allocation.getResourceId(),
                resourceName, allocation.getPoolId(), allocation.getPoolQuantity(), allocation.getFulfillsPoolAllocationId(),
                allocation.getWindowStart(), allocation.getWindowEnd(), allocation.getServiceLocation(),
                allocation.getStatus(), allocation.getOwner(), allocation.getCancelReason(), allocation.getVersion());
    }
}
