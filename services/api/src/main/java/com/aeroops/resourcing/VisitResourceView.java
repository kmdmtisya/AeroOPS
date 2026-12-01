package com.aeroops.resourcing;

import com.aeroops.stands.StandAssignmentView;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record VisitResourceView(
        UUID visitId,
        UUID flightLegId,
        UUID pairingId,
        String aircraftRegistration,
        String lifecycle,
        boolean needsImpactReview,
        List<StandAssignmentView> standHistory,
        List<RequirementView> requirements,
        List<AllocationView> allocations,
        List<ActualDeploymentSegmentView> actualSegments,
        List<WorkAreaMetrics> metricsByWorkArea,
        VisitAggregateMetrics aggregate,
        Instant asOf
) {
}
