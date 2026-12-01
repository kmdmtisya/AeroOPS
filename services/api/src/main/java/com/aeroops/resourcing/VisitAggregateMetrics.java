package com.aeroops.resourcing;

import java.time.Instant;
import java.util.Map;

/** Window-level aggregates (spec §7) — distinct people are a UNION, never a sum of
 * per-work-area subtotals (acceptance scenario 5); staff-hours union each person's own
 * overlapping actual segments before totalling minutes; completeness is null ("N/A") when no
 * allocation in the window required evidence yet, never shown as 0%. */
public record VisitAggregateMetrics(
        Instant windowStart,
        Instant windowEnd,
        Instant asOf,
        int distinctPeopleCount,
        double staffHours,
        boolean provisional,
        Map<String, Integer> namedEquipmentUnitsByType,
        Double actualStaffingCompletenessPercent
) {
}
