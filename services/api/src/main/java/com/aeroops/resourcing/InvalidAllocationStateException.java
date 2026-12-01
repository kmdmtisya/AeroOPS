package com.aeroops.resourcing;

/** Thrown by {@link Allocation}'s guarded transition methods when the requested action
 * isn't valid from the allocation's current status. The controller maps this to 409, same
 * family of response as the overlap/capacity conflicts in {@link AllocationService}. */
public class InvalidAllocationStateException extends RuntimeException {

    public InvalidAllocationStateException(String currentStatus, String action) {
        super("Cannot " + action + " an allocation in status " + currentStatus);
    }
}
