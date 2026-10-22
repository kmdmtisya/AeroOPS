package com.aeroops.airport;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Maps the already-existing {@code airport_tenant} table (migrated in
 * V1__init_core_schema.sql, written to only by dev-seed/tests until now). Read-only from
 * this package — nothing here creates or updates tenants.
 */
@Entity
@Table(name = "airport_tenant")
public class AirportTenant {

    @Id
    private String id;

    @Column(name = "icao_code")
    private String icaoCode;

    @Column(name = "iata_code")
    private String iataCode;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String timezone;

    protected AirportTenant() {
        // JPA
    }

    public String getId() {
        return id;
    }

    public String getIcaoCode() {
        return icaoCode;
    }

    public String getIataCode() {
        return iataCode;
    }

    public String getName() {
        return name;
    }

    public String getTimezone() {
        return timezone;
    }
}
