package com.aeroops.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    List<AuditEvent> findByTenantIdOrderByOccurredAtAsc(String tenantId);

    List<AuditEvent> findByTenantIdAndTargetInOrderByOccurredAtAsc(String tenantId, List<String> targets);
}
