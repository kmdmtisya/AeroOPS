package com.aeroops.resourcing;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure entity test for Allocation's guarded state machine (spec §5: "State transitions must
 * be validated server-side") — part of acceptance scenario 12 ("cancelled allocations
 * produce correct results"). */
class AllocationTest {

    private static final Instant START = Instant.parse("2026-11-18T10:00:00Z");
    private static final Instant END = START.plusSeconds(1800);

    @Test
    void happyPath_proposedThroughCompleted() {
        Allocation allocation = newAllocation();

        allocation.approve("demo.controller");
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_APPROVED);

        allocation.accept();
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_ACCEPTED);

        allocation.start();
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_IN_PROGRESS);

        allocation.pause();
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_PAUSED);

        allocation.resume();
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_IN_PROGRESS);

        allocation.complete();
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_COMPLETED);
    }

    @Test
    void cannotApprove_anAlreadyApprovedAllocation() {
        Allocation allocation = newAllocation();
        allocation.approve("demo.controller");

        assertThatThrownBy(() -> allocation.approve("demo.controller"))
                .isInstanceOf(InvalidAllocationStateException.class);
    }

    @Test
    void cannotStart_beforeAccepted() {
        Allocation allocation = newAllocation();
        allocation.approve("demo.controller");

        assertThatThrownBy(allocation::start).isInstanceOf(InvalidAllocationStateException.class);
    }

    @Test
    void cannotCancel_aCompletedAllocation() {
        Allocation allocation = newAllocation();
        allocation.approve("demo.controller");
        allocation.accept();
        allocation.start();
        allocation.complete();

        assertThatThrownBy(() -> allocation.cancel("changed plan"))
                .isInstanceOf(InvalidAllocationStateException.class);
    }

    @Test
    void cannotMutate_aCancelledAllocation() {
        Allocation allocation = newAllocation();
        allocation.cancel("no longer needed");
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_CANCELLED);

        assertThatThrownBy(() -> allocation.approve("demo.controller"))
                .isInstanceOf(InvalidAllocationStateException.class);
        assertThatThrownBy(() -> allocation.cancel("again"))
                .isInstanceOf(InvalidAllocationStateException.class);
    }

    @Test
    void noShow_onlyValidFromApprovedOrAccepted() {
        Allocation allocation = newAllocation();
        assertThatThrownBy(allocation::noShow).isInstanceOf(InvalidAllocationStateException.class);

        allocation.approve("demo.controller");
        allocation.noShow();
        assertThat(allocation.getStatus()).isEqualTo(Allocation.STATUS_NO_SHOW);
    }

    @Test
    void cancelledAllocation_doesNotOccupyCapacityOrCountForReporting() {
        Allocation allocation = newAllocation();
        allocation.cancel("test");

        assertThat(allocation.occupiesCapacity()).isFalse();
        assertThat(allocation.countsForReporting()).isFalse();
    }

    @Test
    void completedAllocation_countsForReportingButNoLongerOccupiesCapacity() {
        Allocation allocation = newAllocation();
        allocation.approve("demo.controller");
        allocation.accept();
        allocation.start();
        allocation.complete();

        assertThat(allocation.countsForReporting()).isTrue();
        assertThat(allocation.occupiesCapacity()).isFalse();
    }

    private Allocation newAllocation() {
        return Allocation.proposeNamed("demo-airport", UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), START, END, Allocation.LOCATION_AT_STAND);
    }
}
