package com.aeroops.workarea;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkAreaInstanceRepository extends JpaRepository<WorkAreaInstance, UUID> {

    List<WorkAreaInstance> findByTenantIdOrderByMasterIdAsc(String tenantId);

    Optional<WorkAreaInstance> findByIdAndTenantId(UUID id, String tenantId);

    List<WorkAreaInstance> findByTenantIdAndMasterId(String tenantId, UUID masterId);

    List<WorkAreaInstance> findByTenantIdAndTerminal(String tenantId, String terminal);

    Optional<WorkAreaInstance> findByTenantIdAndMasterIdAndScopeAndTerminal(
            String tenantId, UUID masterId, String scope, String terminal);

    // Separate from the method above because a derived "...AndTerminal(null)" query compiles
    // to "terminal = ?" which, under standard SQL null semantics, never matches a NULL
    // column — SHARED/OFF_AIRPORT instances always have a null terminal, so they need this
    // dedicated lookup instead.
    List<WorkAreaInstance> findByTenantIdAndMasterIdAndScope(String tenantId, UUID masterId, String scope);
}
