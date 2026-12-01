package com.aeroops.resourcing;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Plain JUnit test — no Spring context, same precedent as RiskScorerTest. Exercises
 * docs/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md's acceptance scenarios 3, 4, 5, 7, 8, 10 and
 * part of 12 directly against the pure calculation, since the exact numbers these scenarios
 * assert are easiest to prove here rather than through a live HTTP round-trip.
 */
class AllocationMetricsServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-18T10:00:00Z");
    private static final UUID WORK_AREA = UUID.randomUUID();
    private static final String ROLE = "RAMP_AGENT";

    // --- Acceptance scenario 3: 4 required, 3 named assigned -> coverage 75%, shortfall 1 ---

    @Test
    void scenario3_fourRequired_threeNamedAssigned_coverage75PercentShortfallOne() {
        UUID visitId = UUID.randomUUID();
        Requirement requirement = requirement(visitId, 4, NOW, NOW.plusSeconds(1800));
        List<Allocation> allocations = List.of(
                namedAllocation(visitId, requirement.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_APPROVED),
                namedAllocation(visitId, requirement.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_APPROVED),
                namedAllocation(visitId, requirement.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_APPROVED));

        WorkAreaMetrics metrics = AllocationMetricsService.summarizeWorkArea(
                WORK_AREA, ROLE, List.of(requirement), allocations, List.of(), NOW.plusSeconds(60));

        assertThat(metrics.required()).isEqualTo(4);
        assertThat(metrics.assigned()).isEqualTo(3);
        assertThat(metrics.coveragePercent()).isEqualTo(75.0);
        assertThat(metrics.shortfall()).isEqualTo(1);
    }

    @Test
    void requiredZero_coverageIsNullNotDivideByZero() {
        WorkAreaMetrics metrics = AllocationMetricsService.summarizeWorkArea(
                WORK_AREA, ROLE, List.of(), List.of(), List.of(), NOW);

        assertThat(metrics.required()).isZero();
        assertThat(metrics.coveragePercent()).isNull();
        assertThat(metrics.shortfall()).isZero();
    }

    // --- Acceptance scenario 4: three agents work 30 minutes each -> staff-hours 1.5, distinct people 3 ---

    @Test
    void scenario4_threeAgentsThirtyMinutesEach_staffHoursOnePointFive_distinctPeopleThree() {
        UUID visitId = UUID.randomUUID();
        Requirement requirement = requirement(visitId, 3, NOW, NOW.plusSeconds(1800));
        Resource agent1 = person("Agent 1");
        Resource agent2 = person("Agent 2");
        Resource agent3 = person("Agent 3");
        Allocation a1 = namedAllocationFor(visitId, requirement.getId(), agent1.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_COMPLETED);
        Allocation a2 = namedAllocationFor(visitId, requirement.getId(), agent2.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_COMPLETED);
        Allocation a3 = namedAllocationFor(visitId, requirement.getId(), agent3.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_COMPLETED);
        List<Allocation> allocations = List.of(a1, a2, a3);
        List<ActualDeploymentSegment> actuals = List.of(
                actual(a1.getId(), NOW, NOW.plusSeconds(1800)),
                actual(a2.getId(), NOW, NOW.plusSeconds(1800)),
                actual(a3.getId(), NOW, NOW.plusSeconds(1800)));
        Map<UUID, Resource> resourcesById = Map.of(agent1.getId(), agent1, agent2.getId(), agent2, agent3.getId(), agent3);

        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                allocations, actuals, resourcesById, NOW, NOW.plusSeconds(3600), NOW.plusSeconds(1800));

        assertThat(aggregate.distinctPeopleCount()).isEqualTo(3);
        assertThat(aggregate.staffHours()).isEqualTo(1.5);
    }

    // --- Acceptance scenario 5: one person serves two sequential work areas on the same visit ---

    @Test
    void scenario5_onePersonTwoSequentialWorkAreas_visitDistinctCountIncludesPersonOnce() {
        UUID visitId = UUID.randomUUID();
        Resource agent = person("Agent 1");
        UUID otherWorkArea = UUID.randomUUID();
        Requirement req1 = requirement(visitId, WORK_AREA, 1, NOW, NOW.plusSeconds(1800));
        Requirement req2 = requirement(visitId, otherWorkArea, 1, NOW.plusSeconds(1800), NOW.plusSeconds(3600));
        Allocation a1 = namedAllocationFor(visitId, req1.getId(), agent.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_COMPLETED);
        Allocation a2 = namedAllocationFor(visitId, req2.getId(), agent.getId(), NOW.plusSeconds(1800), NOW.plusSeconds(3600), Allocation.STATUS_COMPLETED);
        List<Allocation> allocations = List.of(a1, a2);
        List<ActualDeploymentSegment> actuals = List.of(
                actual(a1.getId(), NOW, NOW.plusSeconds(1800)),
                actual(a2.getId(), NOW.plusSeconds(1800), NOW.plusSeconds(3600)));
        Map<UUID, Resource> resourcesById = Map.of(agent.getId(), agent);

        // Each work area's own row still shows the person once each (not summed into the other).
        WorkAreaMetrics firstArea = AllocationMetricsService.summarizeWorkArea(
                WORK_AREA, ROLE, List.of(req1, req2), allocations, actuals, NOW.plusSeconds(60));
        assertThat(firstArea.assigned()).isEqualTo(1);

        // Visit-level distinct-person total is a union, not a sum of the two work areas' subtotals.
        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                allocations, actuals, resourcesById, NOW, NOW.plusSeconds(3600), NOW.plusSeconds(3600));
        assertThat(aggregate.distinctPeopleCount()).isEqualTo(1);
        assertThat(aggregate.staffHours()).isEqualTo(1.0); // 30 + 30 minutes, union of two back-to-back segments
    }

    // --- Acceptance scenario 7 / 8: replacing pool units with named fulfillment never increases total ---

    @Test
    void scenario7_namedFulfillmentOfPoolAllocation_doesNotDoubleCountTotalStaffing() {
        UUID visitId = UUID.randomUUID();
        Requirement requirement = requirement(visitId, 3, NOW, NOW.plusSeconds(1800));
        Allocation poolAllocation = Allocation.proposePool("demo-airport", visitId, requirement.getId(),
                WORK_AREA, UUID.randomUUID(), 3, NOW, NOW.plusSeconds(1800), Allocation.LOCATION_AT_STAND);

        // Before any named fulfillment: pool contributes its full quantity (3).
        WorkAreaMetrics beforeFulfillment = AllocationMetricsService.summarizeWorkArea(
                WORK_AREA, ROLE, List.of(requirement), List.of(poolAllocation), List.of(), NOW.plusSeconds(60));
        assertThat(beforeFulfillment.assigned()).isEqualTo(3);

        // Replace all 3 pool units with 3 named allocations fulfilling that pool allocation.
        List<Allocation> withNamedFulfillment = new java.util.ArrayList<>(List.of(poolAllocation));
        for (int i = 0; i < 3; i++) {
            withNamedFulfillment.add(Allocation.proposeNamedFulfillingPool("demo-airport", visitId, requirement.getId(),
                    WORK_AREA, UUID.randomUUID(), NOW, NOW.plusSeconds(1800), Allocation.LOCATION_AT_STAND, poolAllocation.getId()));
        }

        WorkAreaMetrics afterFulfillment = AllocationMetricsService.summarizeWorkArea(
                WORK_AREA, ROLE, List.of(requirement), withNamedFulfillment, List.of(), NOW.plusSeconds(60));
        // 3 named (replacing) + (3 pool - 3 fulfilled) = 3 + 0 = 3, never 6.
        assertThat(afterFulfillment.assigned()).isEqualTo(3);
    }

    // --- Acceptance scenario 10: missing actual evidence shows as incomplete, not a confirmed zero ---

    @Test
    void scenario10_missingActualEvidence_completenessReflectsGap_notFabricatedZero() {
        UUID visitId = UUID.randomUUID();
        Requirement requirement = requirement(visitId, 1, NOW, NOW.plusSeconds(1800));
        Resource agent = person("Agent 1");
        Allocation accepted = namedAllocationFor(visitId, requirement.getId(), agent.getId(),
                NOW, NOW.plusSeconds(1800), Allocation.STATUS_ACCEPTED);
        // No actual segment recorded at all for this allocation — missing evidence.

        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                List.of(accepted), List.of(), Map.of(agent.getId(), agent), NOW, NOW.plusSeconds(1800), NOW.plusSeconds(60));

        assertThat(aggregate.actualStaffingCompletenessPercent()).isEqualTo(0.0);
        // Not-yet-accepted/pre-work allocations never count as "missing" in the first place.
        Allocation stillProposed = namedAllocationFor(visitId, requirement.getId(), UUID.randomUUID(),
                NOW, NOW.plusSeconds(1800), Allocation.STATUS_PROPOSED);
        VisitAggregateMetrics noWorkExpectedYet = AllocationMetricsService.aggregate(
                List.of(stillProposed), List.of(), Map.of(), NOW, NOW.plusSeconds(1800), NOW.plusSeconds(60));
        assertThat(noWorkExpectedYet.actualStaffingCompletenessPercent()).isNull();
    }

    // --- Acceptance scenario 12 (partial): open/ongoing segment is provisional and counted through asOf ---

    @Test
    void scenario12_openSegment_isProvisionalAndCountedThroughAsOf() {
        UUID visitId = UUID.randomUUID();
        Requirement requirement = requirement(visitId, 1, NOW, NOW.plusSeconds(7200));
        Resource agent = person("Agent 1");
        Allocation allocation = namedAllocationFor(visitId, requirement.getId(), agent.getId(),
                NOW, NOW.plusSeconds(7200), Allocation.STATUS_IN_PROGRESS);
        ActualDeploymentSegment ongoing = ActualDeploymentSegment.record(
                "demo-airport", allocation.getId(), NOW, null, "handler-app", Allocation.LOCATION_AT_STAND, null);

        Instant asOf = NOW.plusSeconds(1800); // 30 minutes into an ongoing segment
        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                List.of(allocation), List.of(ongoing), Map.of(agent.getId(), agent), NOW, NOW.plusSeconds(7200), asOf);

        assertThat(aggregate.provisional()).isTrue();
        assertThat(aggregate.staffHours()).isEqualTo(0.5);

        WorkAreaMetrics atAsOf = AllocationMetricsService.summarizeWorkArea(
                WORK_AREA, ROLE, List.of(requirement), List.of(allocation), List.of(ongoing), asOf);
        assertThat(atAsOf.actual()).isEqualTo(1);
    }

    @Test
    void scenario12_midnightSpanningInterval_unionsCorrectly() {
        Resource agent = person("Night Agent");
        UUID visitId = UUID.randomUUID();
        Requirement requirement = requirement(visitId, 1, Instant.parse("2026-11-18T23:00:00Z"), Instant.parse("2026-11-19T02:00:00Z"));
        Allocation allocation = namedAllocationFor(visitId, requirement.getId(), agent.getId(),
                Instant.parse("2026-11-18T23:00:00Z"), Instant.parse("2026-11-19T02:00:00Z"), Allocation.STATUS_COMPLETED);
        ActualDeploymentSegment segment = actual(allocation.getId(),
                Instant.parse("2026-11-18T23:00:00Z"), Instant.parse("2026-11-19T01:00:00Z"));

        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                List.of(allocation), List.of(segment), Map.of(agent.getId(), agent),
                Instant.parse("2026-11-18T00:00:00Z"), Instant.parse("2026-11-19T23:59:59Z"), Instant.parse("2026-11-19T03:00:00Z"));

        assertThat(aggregate.staffHours()).isEqualTo(2.0);
    }

    @Test
    void cancelledAllocation_neverCountsAsRequiringEvidence() {
        UUID visitId = UUID.randomUUID();
        Requirement requirement = requirement(visitId, 1, NOW, NOW.plusSeconds(1800));
        Allocation cancelled = namedAllocation(visitId, requirement.getId(), NOW, NOW.plusSeconds(1800), Allocation.STATUS_CANCELLED);

        VisitAggregateMetrics aggregate = AllocationMetricsService.aggregate(
                List.of(cancelled), List.of(), Map.of(), NOW, NOW.plusSeconds(1800), NOW.plusSeconds(60));

        assertThat(aggregate.actualStaffingCompletenessPercent()).isNull();
    }

    private static Requirement requirement(UUID visitId, int quantity, Instant start, Instant end) {
        return requirement(visitId, WORK_AREA, quantity, start, end);
    }

    private static Requirement requirement(UUID visitId, UUID workAreaInstanceId, int quantity, Instant start, Instant end) {
        return Requirement.fromTemplate("demo-airport", visitId, UUID.randomUUID(), workAreaInstanceId, ROLE,
                quantity, start, end, 1);
    }

    private static Allocation namedAllocation(UUID visitId, UUID requirementId, Instant start, Instant end, String status) {
        return namedAllocationFor(visitId, requirementId, UUID.randomUUID(), start, end, status);
    }

    private static Allocation namedAllocationFor(UUID visitId, UUID requirementId, UUID resourceId,
                                                   Instant start, Instant end, String status) {
        Allocation allocation = Allocation.proposeNamed("demo-airport", visitId, requirementId, WORK_AREA, resourceId,
                start, end, Allocation.LOCATION_AT_STAND);
        advanceTo(allocation, status);
        return allocation;
    }

    /** Drives the allocation through its guarded state machine to reach {@code status},
     * exactly like a real caller would (approve -> accept -> start -> complete), rather than
     * reflection-poking the field — this also incidentally re-proves the transition guards. */
    private static void advanceTo(Allocation allocation, String status) {
        if (Allocation.STATUS_PROPOSED.equals(status)) return;
        allocation.approve("demo.controller");
        if (Allocation.STATUS_APPROVED.equals(status)) return;
        if (Allocation.STATUS_CANCELLED.equals(status)) {
            allocation.cancel("test");
            return;
        }
        allocation.accept();
        if (Allocation.STATUS_ACCEPTED.equals(status)) return;
        allocation.start();
        if (Allocation.STATUS_IN_PROGRESS.equals(status)) return;
        allocation.complete();
    }

    private static Resource person(String name) {
        return Resource.create("demo-airport", Resource.KIND_PERSON, "Ground Handling Co. (demo)", ROLE, name,
                null, null, WORK_AREA);
    }

    private static ActualDeploymentSegment actual(UUID allocationId, Instant start, Instant end) {
        return ActualDeploymentSegment.record("demo-airport", allocationId, start, end, "handler-app",
                Allocation.LOCATION_AT_STAND, null);
    }
}
