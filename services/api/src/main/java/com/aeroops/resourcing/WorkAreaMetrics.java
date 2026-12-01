package com.aeroops.resourcing;

import java.util.UUID;

/** One work-area/role row at a single instant ({@code asOf}) — spec §7's
 * required/assigned/actual/coverage/shortfall metrics, each separately labelled per the
 * spec's explicit "show totals by unit/type" rule (never summed across roles). */
public record WorkAreaMetrics(
        UUID workAreaInstanceId,
        String roleOrType,
        int required,
        int assigned,
        int actual,
        Double coveragePercent,
        int shortfall
) {
}
