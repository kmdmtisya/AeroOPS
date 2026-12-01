package com.aeroops.resourcing;

import java.time.Instant;
import java.util.UUID;

public record ActualDeploymentSegmentView(UUID id, UUID allocationId, Instant actualStart, Instant actualEnd,
                                           boolean ongoing, String confirmationSource, String serviceLocation,
                                           UUID standAssignmentId, boolean unattributed) {

    public static ActualDeploymentSegmentView from(ActualDeploymentSegment segment) {
        return new ActualDeploymentSegmentView(segment.getId(), segment.getAllocationId(), segment.getActualStart(),
                segment.getActualEnd(), segment.isOngoing(), segment.getConfirmationSource(),
                segment.getServiceLocation(), segment.getStandAssignmentId(), segment.isUnattributed());
    }
}
