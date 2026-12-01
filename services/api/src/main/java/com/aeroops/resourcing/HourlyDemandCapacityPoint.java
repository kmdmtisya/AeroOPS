package com.aeroops.resourcing;

import java.time.Instant;

/**
 * One hour's combined required/assigned count across every work area at a terminal — a
 * deliberate simplification for the dashboard's top-line demand/capacity chart (spec §8).
 * Known limitation: this combines PERSON- and EQUIPMENT-role work areas into one count
 * rather than keeping them separate series, unlike {@link WorkAreaMetrics} (per-role,
 * per-work-area) which the Terminal Resource Dashboard also exposes for the detailed,
 * correctly-separated breakdown — see docs/AEROOPS_EXECUTION_PLAN_PHASE10.md.
 */
public record HourlyDemandCapacityPoint(Instant hourStart, int requiredCount, int assignedCount) {
}
