package com.aeroops.turnarounds;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TurnaroundPairingRepository extends JpaRepository<TurnaroundPairing, UUID> {

    Optional<TurnaroundPairing> findByIdAndTenantId(UUID id, String tenantId);

    List<TurnaroundPairing> findByTenantIdOrderByCreatedAtDesc(String tenantId);

    List<TurnaroundPairing> findByTenantIdAndAirportIcaoOrderByCreatedAtDesc(String tenantId, String airportIcao);

    List<TurnaroundPairing> findByTenantIdAndStatus(String tenantId, String status);

    Optional<TurnaroundPairing> findByTenantIdAndInboundFlightIdAndOutboundFlightId(
            String tenantId, UUID inboundFlightId, UUID outboundFlightId);

    List<TurnaroundPairing> findByTenantIdAndInboundFlightId(String tenantId, UUID inboundFlightId);

    List<TurnaroundPairing> findByTenantIdAndOutboundFlightId(String tenantId, UUID outboundFlightId);
}
