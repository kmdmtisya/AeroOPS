package com.aeroops.resourcing;

import java.util.UUID;

/**
 * One aircraft visit's required/assigned/actual/shortfall for one specific work area/role —
 * the drill-down row behind the Terminal Resource Dashboard's per-terminal work-area
 * dropdown ("which aircraft are in this work area, and how are they doing"). Deliberately
 * kept at the same (visit, workAreaInstanceId, roleOrType) granularity as
 * {@link WorkAreaMetrics} rather than summed across roles — a visit with two different roles
 * in the same work area gets two rows, never one row with roles added together (spec §7:
 * never add different units/roles into one count).
 */
public record WorkAreaVisitEntry(
        UUID workAreaInstanceId,
        UUID visitId,
        UUID flightLegId,
        String roleOrType,
        int required,
        int assigned,
        int actual,
        int shortfall
) {
}
