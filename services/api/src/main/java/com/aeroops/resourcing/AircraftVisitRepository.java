package com.aeroops.resourcing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AircraftVisitRepository extends JpaRepository<AircraftVisit, UUID> {

    Optional<AircraftVisit> findByTenantIdAndFlightLegId(String tenantId, UUID flightLegId);

    Optional<AircraftVisit> findByIdAndTenantId(UUID id, String tenantId);

    List<AircraftVisit> findByTenantIdAndFlightLegIdIn(String tenantId, List<UUID> flightLegIds);
}
