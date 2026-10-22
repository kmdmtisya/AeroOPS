package com.aeroops.airport;

public record AirportView(String id, String icaoCode, String iataCode, String name, String timezone) {

    public static AirportView from(AirportTenant tenant) {
        return new AirportView(tenant.getId(), tenant.getIcaoCode(), tenant.getIataCode(),
                tenant.getName(), tenant.getTimezone());
    }
}
