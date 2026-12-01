package com.aeroops.resourcing;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure computation, no Spring/DB dependency — every input passed explicitly, same shape as
 * {@link com.aeroops.risk.RiskScorer} (see that class's own javadoc for why: unit-testable
 * with plain JUnit, no Spring context). Implements the counting/KPI rules in
 * docs/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md §7.
 *
 * Known, documented simplification: pooled EQUIPMENT is not currently broken out in
 * {@link VisitAggregateMetrics#namedEquipmentUnitsByType()} — only NAMED equipment resources
 * are counted there. Pooled equipment capacity/usage is still visible via the work-area-level
 * required/assigned/actual numbers (which do cover POOL allocations); this is a scope
 * limitation of the equipment-by-type rollup specifically, not a miscount elsewhere.
 */
public final class AllocationMetricsService {

    private static final Set<String> REQUIRES_EVIDENCE_STATUSES = Set.of(
            Allocation.STATUS_ACCEPTED, Allocation.STATUS_IN_PROGRESS, Allocation.STATUS_PAUSED, Allocation.STATUS_COMPLETED);

    private AllocationMetricsService() {
        // static-only, like a pure function library — no state to construct
    }

    /**
     * One work-area/role row's required/assigned/actual/coverage/shortfall at {@code asOf}.
     * {@code allocations} and {@code actualSegments} may be passed for the whole visit (or
     * terminal) — this method does its own scoping to the requirements that match
     * {@code workAreaInstanceId}/{@code roleOrType}, then to the allocations proposed against
     * those requirements.
     */
    public static WorkAreaMetrics summarizeWorkArea(UUID workAreaInstanceId, String roleOrType,
                                                      List<Requirement> requirements, List<Allocation> allocations,
                                                      List<ActualDeploymentSegment> actualSegments, Instant asOf) {
        Set<UUID> requirementIds = requirements.stream()
                .filter(r -> r.getWorkAreaInstanceId().equals(workAreaInstanceId) && r.getRoleOrType().equals(roleOrType))
                .map(Requirement::getId)
                .collect(java.util.stream.Collectors.toSet());

        int required = requirements.stream()
                .filter(r -> requirementIds.contains(r.getId()))
                .filter(r -> contains(r.getWindowStart(), r.getWindowEnd(), asOf))
                .mapToInt(Requirement::getQuantity)
                .sum();

        List<Allocation> allocGroup = allocations.stream()
                .filter(a -> workAreaInstanceId.equals(a.getWorkAreaInstanceId()))
                .filter(a -> a.getRequirementId() != null && requirementIds.contains(a.getRequirementId()))
                .toList();

        int namedCount = (int) allocGroup.stream()
                .filter(a -> Allocation.MODE_NAMED.equals(a.getMode()))
                .filter(Allocation::countsForReporting)
                .filter(a -> contains(a.getWindowStart(), a.getWindowEnd(), asOf))
                .count();

        int poolContribution = 0;
        for (Allocation pool : allocGroup) {
            if (!Allocation.MODE_POOL.equals(pool.getMode()) || !pool.countsForReporting()
                    || !contains(pool.getWindowStart(), pool.getWindowEnd(), asOf)) {
                continue;
            }
            long fulfilled = allocations.stream()
                    .filter(a -> Allocation.MODE_NAMED.equals(a.getMode()) && a.countsForReporting())
                    .filter(a -> pool.getId().equals(a.getFulfillsPoolAllocationId()))
                    .filter(a -> contains(a.getWindowStart(), a.getWindowEnd(), asOf))
                    .count();
            int poolQuantity = pool.getPoolQuantity() == null ? 0 : pool.getPoolQuantity();
            poolContribution += Math.max(poolQuantity - (int) fulfilled, 0);
        }
        int assigned = namedCount + poolContribution;
        int actual = computeActualAt(allocGroup, actualSegments, asOf);

        Double coveragePercent = required == 0 ? null : (Math.min(required, assigned) * 100.0 / required);
        int shortfall = Math.max(required - assigned, 0);

        return new WorkAreaMetrics(workAreaInstanceId, roleOrType, required, assigned, actual, coveragePercent, shortfall);
    }

    private static int computeActualAt(List<Allocation> allocGroup, List<ActualDeploymentSegment> actualSegments,
                                        Instant asOf) {
        Map<UUID, Allocation> byId = new HashMap<>();
        allocGroup.forEach(a -> byId.put(a.getId(), a));

        Set<UUID> namedAllocationsActive = new HashSet<>();
        int poolActive = 0;
        for (ActualDeploymentSegment segment : actualSegments) {
            Allocation allocation = byId.get(segment.getAllocationId());
            if (allocation == null) {
                continue;
            }
            // Ongoing (actualEnd == null) segments are active at asOf as long as they've
            // started — don't clip an ongoing segment's end to asOf and then test
            // "contains", which would always exclude the instant asOf itself.
            boolean activeAtAsOf = !segment.getActualStart().isAfter(asOf)
                    && (segment.getActualEnd() == null || segment.getActualEnd().isAfter(asOf));
            if (!activeAtAsOf) {
                continue;
            }
            if (Allocation.MODE_NAMED.equals(allocation.getMode())) {
                namedAllocationsActive.add(allocation.getId());
            } else {
                poolActive += allocation.getPoolQuantity() == null ? 0 : allocation.getPoolQuantity();
            }
        }
        return namedAllocationsActive.size() + poolActive;
    }

    /** Window-level aggregates: distinct people (union, not sum), staff-hours (per-person
     * interval union), named equipment units by type, actual-staffing completeness. */
    public static VisitAggregateMetrics aggregate(List<Allocation> allocations, List<ActualDeploymentSegment> actualSegments,
                                                    Map<UUID, Resource> resourcesById,
                                                    Instant windowStart, Instant windowEnd, Instant asOf) {
        Map<UUID, Allocation> allocationsById = new HashMap<>();
        allocations.forEach(a -> allocationsById.put(a.getId(), a));

        Map<UUID, List<Instant[]>> intervalsByPerson = new HashMap<>();
        Map<String, Set<UUID>> equipmentByType = new HashMap<>();
        boolean provisional = false;

        for (ActualDeploymentSegment segment : actualSegments) {
            Allocation allocation = allocationsById.get(segment.getAllocationId());
            if (allocation == null || !Allocation.MODE_NAMED.equals(allocation.getMode())) {
                continue;
            }
            Instant effectiveEnd = segment.getActualEnd() == null ? asOf : segment.getActualEnd();
            Instant clippedStart = segment.getActualStart().isBefore(windowStart) ? windowStart : segment.getActualStart();
            Instant clippedEnd = effectiveEnd.isAfter(windowEnd) ? windowEnd : effectiveEnd;
            if (!clippedStart.isBefore(clippedEnd)) {
                continue; // no overlap with the reporting window
            }
            if (segment.isOngoing()) {
                provisional = true;
            }

            Resource resource = resourcesById.get(allocation.getResourceId());
            if (resource == null) {
                continue;
            }
            if (Resource.KIND_PERSON.equals(resource.getKind())) {
                intervalsByPerson.computeIfAbsent(resource.getId(), k -> new ArrayList<>())
                        .add(new Instant[]{clippedStart, clippedEnd});
            } else if (Resource.KIND_EQUIPMENT.equals(resource.getKind())) {
                equipmentByType.computeIfAbsent(resource.getRoleOrType(), k -> new HashSet<>()).add(resource.getId());
            }
        }

        int distinctPeople = intervalsByPerson.size();
        double totalMinutes = 0;
        for (List<Instant[]> intervals : intervalsByPerson.values()) {
            totalMinutes += unionMinutes(intervals);
        }

        Map<String, Integer> equipmentUnitsByType = new HashMap<>();
        equipmentByType.forEach((type, ids) -> equipmentUnitsByType.put(type, ids.size()));

        // Actual-staffing completeness: of allocations whose work was supposed to have
        // started (ACCEPTED or beyond) and whose window overlaps the reporting window, what
        // fraction have at least one actual segment recorded. Allocations not yet accepted,
        // or cancelled/no-show, are excluded — missing evidence is only "missing" once work
        // was expected to happen.
        Set<UUID> allocationsWithEvidence = new HashSet<>();
        actualSegments.forEach(s -> allocationsWithEvidence.add(s.getAllocationId()));

        List<Allocation> requiringEvidence = allocations.stream()
                .filter(a -> REQUIRES_EVIDENCE_STATUSES.contains(a.getStatus()))
                .filter(a -> a.getWindowStart().isBefore(windowEnd) && a.getWindowEnd().isAfter(windowStart))
                .toList();
        Double completeness = requiringEvidence.isEmpty() ? null
                : (requiringEvidence.stream().filter(a -> allocationsWithEvidence.contains(a.getId())).count()
                        * 100.0 / requiringEvidence.size());

        return new VisitAggregateMetrics(windowStart, windowEnd, asOf, distinctPeople, totalMinutes / 60.0,
                provisional, equipmentUnitsByType, completeness);
    }

    /** Minutes covered by the union of possibly-overlapping/adjacent intervals — never sums
     * raw interval lengths directly, which would double-count overlaps (spec §7). */
    private static long unionMinutes(List<Instant[]> intervals) {
        List<Instant[]> sorted = new ArrayList<>(intervals);
        sorted.sort((a, b) -> a[0].compareTo(b[0]));
        long totalSeconds = 0;
        Instant currentStart = null;
        Instant currentEnd = null;
        for (Instant[] interval : sorted) {
            if (currentStart == null) {
                currentStart = interval[0];
                currentEnd = interval[1];
            } else if (!interval[0].isAfter(currentEnd)) {
                if (interval[1].isAfter(currentEnd)) {
                    currentEnd = interval[1];
                }
            } else {
                totalSeconds += Duration.between(currentStart, currentEnd).toSeconds();
                currentStart = interval[0];
                currentEnd = interval[1];
            }
        }
        if (currentStart != null) {
            totalSeconds += Duration.between(currentStart, currentEnd).toSeconds();
        }
        return totalSeconds / 60;
    }

    /** Half-open [start,end) containment, per spec §4. */
    private static boolean contains(Instant start, Instant end, Instant t) {
        return !t.isBefore(start) && t.isBefore(end);
    }
}
