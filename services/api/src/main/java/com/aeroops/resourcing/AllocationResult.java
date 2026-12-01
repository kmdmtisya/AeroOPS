package com.aeroops.resourcing;

import java.util.List;

/** Outcome of one allocation-propose attempt — same "conflict sentinel, not exception" shape
 * as {@code com.aeroops.stands.StandAssignmentResult}. */
public record AllocationResult(boolean conflict, String conflictReason, List<Allocation> conflicting,
                                Allocation allocation) {

    public static AllocationResult conflict(String reason, List<Allocation> conflicting) {
        return new AllocationResult(true, reason, conflicting, null);
    }

    public static AllocationResult created(Allocation allocation) {
        return new AllocationResult(false, null, List.of(), allocation);
    }
}
