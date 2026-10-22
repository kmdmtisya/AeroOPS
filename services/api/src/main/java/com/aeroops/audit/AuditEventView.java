package com.aeroops.audit;

import java.time.Instant;
import java.util.UUID;

public record AuditEventView(UUID id, String actor, String action, String target,
                              String beforeRef, String afterRef, Instant occurredAt) {

    public static AuditEventView from(AuditEvent event) {
        return new AuditEventView(event.getId(), event.getActor(), event.getAction(), event.getTarget(),
                event.getBeforeRef(), event.getAfterRef(), event.getOccurredAt());
    }
}
