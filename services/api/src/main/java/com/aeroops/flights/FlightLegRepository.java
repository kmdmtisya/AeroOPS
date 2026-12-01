package com.aeroops.flights;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FlightLegRepository extends JpaRepository<FlightLeg, UUID> {

    List<FlightLeg> findByTenantIdOrderByScheduledOnBlockAsc(String tenantId);

    /** Unordered full-tenant fetch for the flight-ops dashboard, which filters/groups the
     * whole set in memory (reasonable at this system's current scale, same convention as
     * TurnaroundPairingService and the frontend's client-side Analytics/Overview pages —
     * see docs/AEROOPS_EXECUTION_PLAN_PHASE8.md's scaling note). */
    List<FlightLeg> findByTenantId(String tenantId);

    Optional<FlightLeg> findByIdAndTenantId(UUID id, String tenantId);

    List<FlightLeg> findByIdInAndTenantId(List<UUID> ids, String tenantId);

    Optional<FlightLeg> findByTenantIdAndSourceSystemAndExternalId(
            String tenantId, String sourceSystem, String externalId);

    /** Used by TurnaroundPairingService to find candidate inbound/outbound flights for a
     * given aircraft — registration is nullable on most flights (only populated by a
     * provider that reports it, e.g. FlightAware), so this naturally only ever matches
     * flights that actually carry one. */
    List<FlightLeg> findByTenantIdAndAircraftRegistration(String tenantId, String aircraftRegistration);

    /** Distinct registrations currently known for this tenant, used to iterate candidate
     * aircraft when proposing pairings rather than scanning every flight pairwise. */
    @Query("select distinct f.aircraftRegistration from FlightLeg f " +
            "where f.tenantId = :tenantId and f.aircraftRegistration is not null")
    List<String> findDistinctAircraftRegistrationsByTenantId(@Param("tenantId") String tenantId);

    /** Used by TerminalResourceController to find the visit set for one terminal/day —
     * terminal filtering (origin OR destination) is done in memory by the caller, same
     * "filter the day's set in memory" convention as the dashboard query above. */
    List<FlightLeg> findByTenantIdAndServiceDate(String tenantId, LocalDate serviceDate);
}
