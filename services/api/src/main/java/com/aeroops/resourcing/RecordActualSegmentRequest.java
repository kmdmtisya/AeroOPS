package com.aeroops.resourcing;

import java.time.Instant;
import java.util.UUID;

public record RecordActualSegmentRequest(
        Instant actualStart,
        Instant actualEnd,
        String confirmationSource,
        String serviceLocation,
        UUID standAssignmentId
) {
}
