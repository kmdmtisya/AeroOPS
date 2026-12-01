package com.aeroops.resourcing;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record TerminalResourceSummaryView(
        String terminal,
        LocalDate date,
        Instant asOf,
        List<WorkAreaMetrics> byWorkArea,
        List<HourlyDemandCapacityPoint> hourlySeries,
        List<RankedAtRiskVisit> atRiskVisits,
        Map<String, Integer> namedEquipmentUnitsByType,
        /** Keyed by work-area-instance id — the drill-down behind the dashboard's
         * per-terminal work-area dropdown. See {@link WorkAreaVisitEntry}. */
        Map<UUID, List<WorkAreaVisitEntry>> visitsByWorkArea
) {
}
