package com.aeroops.airport.reference;

/**
 * Enrichment data for one airport code — city/country for the dashboard's route/city
 * insights and flight-detail drawer. Looked up from a small, static, shipped-with-the-app
 * reference table (see {@link AirportReferenceData}), not a live geocoding service.
 *
 * <p>A code absent from the table resolves to an instance with only {@code icaoCode} (or
 * only the code actually asked for) populated and every other field {@code null} — callers
 * must render "Not available," never guess a city/country for an unknown code.
 */
public record AirportInfo(String icaoCode, String iataCode, String name, String city, String country) {

    public static AirportInfo unknown(String code) {
        return new AirportInfo(code, null, null, null, null);
    }
}
