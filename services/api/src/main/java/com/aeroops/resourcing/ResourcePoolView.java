package com.aeroops.resourcing;

import java.time.Instant;
import java.util.UUID;

public record ResourcePoolView(UUID id, UUID workAreaInstanceId, String roleOrType, int capacity,
                                Instant availabilityStart, Instant availabilityEnd) {

    public static ResourcePoolView from(ResourcePool pool) {
        return new ResourcePoolView(pool.getId(), pool.getWorkAreaInstanceId(), pool.getRoleOrType(),
                pool.getCapacity(), pool.getAvailabilityStart(), pool.getAvailabilityEnd());
    }
}
