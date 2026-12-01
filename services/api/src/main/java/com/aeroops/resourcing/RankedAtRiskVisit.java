package com.aeroops.resourcing;

import java.util.UUID;

public record RankedAtRiskVisit(UUID flightLegId, UUID visitId, int totalShortfall, boolean needsImpactReview) {
}
