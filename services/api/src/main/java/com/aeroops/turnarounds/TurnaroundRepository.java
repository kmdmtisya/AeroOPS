package com.aeroops.turnarounds;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TurnaroundRepository extends JpaRepository<Turnaround, UUID> {

    Optional<Turnaround> findByIdAndTenantId(UUID id, String tenantId);

    Optional<Turnaround> findByFlightIdAndTenantId(UUID flightId, String tenantId);

    List<Turnaround> findByFlightIdInAndTenantId(List<UUID> flightIds, String tenantId);

    /** Used by the batch endpoint's "no flightIds filter" case — matches
     * {@code RiskController.riskBatch}'s own "no flightIds means every flight in the
     * tenant" convention, which this endpoint had not previously implemented (found live
     * once the tenant's real flight count made the filtered form's query string too large
     * for the frontend to send at all). */
    List<Turnaround> findByTenantId(String tenantId);
}
