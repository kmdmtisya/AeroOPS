package com.aeroops.feed.flightaware;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/**
 * Best-effort hypothesis for one flight entry in FlightAware AeroAPI's airport-flights
 * response (the real endpoint used for an airport's scheduled/actual arrivals and
 * departures). <strong>NOT verified against FlightAware's actual (login-gated) API
 * reference</strong> — field names below follow general airline-data conventions (and the
 * handful of field names visible on FlightAware's public marketing page) but have not been
 * checked against a real response. See {@link FlightAwareFeedProperties}'s javadoc.
 *
 * <p>{@code @JsonIgnoreProperties(ignoreUnknown = true)} everywhere so a real response with
 * different/additional field names degrades to missing values rather than a crash — the
 * same resilience choice {@code OpenSkyFlightRecord} makes, more important here since this
 * mapping is unverified rather than merely incomplete.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FlightAwareFlightRecord(
        @JsonProperty("fa_flight_id") String faFlightId,
        @JsonProperty("ident") String ident,
        @JsonProperty("ident_icao") String identIcao,
        @JsonProperty("ident_iata") String identIata,
        @JsonProperty("operator") String operatorIcao,
        @JsonProperty("operator_iata") String operatorIata,
        @JsonProperty("flight_number") String flightNumber,
        @JsonProperty("codeshares") List<String> codeshares,
        @JsonProperty("registration") String registration,
        @JsonProperty("aircraft_type") String aircraftType,
        // Deliberately JsonNode, not a fixed record: unverified whether AeroAPI represents
        // this as a plain ICAO string or a nested object — a fixed record type would throw
        // on deserialization if the real shape turns out to be a string. FlightAwareFlightMapper
        // (not this class) is responsible for reading either shape out of the raw node.
        @JsonProperty("origin") JsonNode origin,
        @JsonProperty("destination") JsonNode destination,
        @JsonProperty("terminal_origin") String terminalOrigin,
        @JsonProperty("terminal_destination") String terminalDestination,
        @JsonProperty("gate_origin") String gateOrigin,
        @JsonProperty("gate_destination") String gateDestination,
        @JsonProperty("scheduled_out") String scheduledOut,
        @JsonProperty("estimated_out") String estimatedOut,
        @JsonProperty("actual_out") String actualOut,
        @JsonProperty("scheduled_off") String scheduledOff,
        @JsonProperty("estimated_off") String estimatedOff,
        @JsonProperty("actual_off") String actualOff,
        @JsonProperty("scheduled_on") String scheduledOn,
        @JsonProperty("estimated_on") String estimatedOn,
        @JsonProperty("actual_on") String actualOn,
        @JsonProperty("scheduled_in") String scheduledIn,
        @JsonProperty("estimated_in") String estimatedIn,
        @JsonProperty("actual_in") String actualIn,
        @JsonProperty("status") String status,
        @JsonProperty("cancelled") Boolean cancelled,
        @JsonProperty("diverted") Boolean diverted
) {
}
