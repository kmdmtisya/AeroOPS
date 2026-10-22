package com.aeroops.airport;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AirportTenantRepository extends JpaRepository<AirportTenant, String> {
}
