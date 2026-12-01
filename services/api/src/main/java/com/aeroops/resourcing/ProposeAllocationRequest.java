package com.aeroops.resourcing;

import java.time.Instant;
import java.util.UUID;

/**
 * mode = NAMED requires resourceId (and optionally fulfillsPoolAllocationId, to replace one
 * unit of an existing pool reservation); mode = POOL requires poolId + poolQuantity.
 */
public record ProposeAllocationRequest(
        UUID requirementId,
        UUID workAreaInstanceId,
        String mode,
        UUID resourceId,
        UUID fulfillsPoolAllocationId,
        UUID poolId,
        Integer poolQuantity,
        Instant windowStart,
        Instant windowEnd,
        String serviceLocation
) {
}
