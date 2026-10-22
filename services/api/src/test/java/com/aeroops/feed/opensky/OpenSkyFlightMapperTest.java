package com.aeroops.feed.opensky;

import com.aeroops.flights.FlightEventPayload;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pure-function tests for the OpenSky -> FlightEventPayload mapping — no Spring context,
 * no network, matching the role RiskScorerTest plays for RiskScorer.
 */
class OpenSkyFlightMapperTest {

    private static final String AIRPORT = "OMDB";

    @Test
    void arrival_mapsToOnBlockWithActualOnBlockOnly() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "UAE202 ", "EGLL", AIRPORT, 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(result).isPresent();
        FlightEventPayload payload = result.get();
        assertThat(payload.carrier()).isEqualTo("UAE");
        assertThat(payload.flightNumber()).isEqualTo("202");
        assertThat(payload.origin()).isEqualTo("EGLL");
        assertThat(payload.destination()).isEqualTo(AIRPORT);
        assertThat(payload.lifecycle()).isEqualTo("ON_BLOCK");
        assertThat(payload.actualOnBlock()).isEqualTo(Instant.ofEpochSecond(1_700_010_000L));
        assertThat(payload.actualOffBlock()).isNull();
        assertThat(payload.scheduledOnBlock()).isNull();
        assertThat(payload.estimatedOnBlock()).isNull();
        assertThat(payload.scheduledOffBlock()).isNull();
        assertThat(payload.estimatedOffBlock()).isNull();
        assertThat(payload.serviceDate()).isEqualTo(
                Instant.ofEpochSecond(1_700_010_000L).atZone(ZoneOffset.UTC).toLocalDate());
    }

    @Test
    void departure_mapsToOffBlockWithActualOffBlockOnly() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "UAE203", AIRPORT, "EGLL", 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.DEPARTURE, AIRPORT);

        assertThat(result).isPresent();
        FlightEventPayload payload = result.get();
        assertThat(payload.carrier()).isEqualTo("UAE");
        assertThat(payload.flightNumber()).isEqualTo("203");
        assertThat(payload.origin()).isEqualTo(AIRPORT);
        assertThat(payload.destination()).isEqualTo("EGLL");
        assertThat(payload.lifecycle()).isEqualTo("OFF_BLOCK");
        assertThat(payload.actualOffBlock()).isEqualTo(Instant.ofEpochSecond(1_700_000_000L));
        assertThat(payload.actualOnBlock()).isNull();
    }

    @Test
    void arrival_withNullDepartureAirport_isSkipped() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "UAE202", null, AIRPORT, 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(result).isEmpty();
    }

    @Test
    void arrival_withOtherAirportEqualToConfiguredAirport_isSkipped_asUnreliableSelfReferentialRoute() {
        // Confirmed live against real OpenSky data: estDepartureAirport sometimes equals the
        // arrival airport itself for an arrival record — an international flight can't depart
        // from and arrive at the same airport, so this is OpenSky's own estimate being wrong,
        // not a real route. Must be skipped, not mapped as OMDB -> OMDB.
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "FDB5CH", AIRPORT, AIRPORT, 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(result).isEmpty();
    }

    @Test
    void record_withBlankCallsign_isSkipped() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "   ", "EGLL", AIRPORT, 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(result).isEmpty();
    }

    @Test
    void record_withNullCallsign_isSkipped() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                null, "EGLL", AIRPORT, 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(result).isEmpty();
    }

    @Test
    void record_withNullTimestampForDirection_isSkipped() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "UAE202", "EGLL", AIRPORT, 1_700_000_000L, null);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(result).isEmpty();
    }

    @Test
    void callsignWithNoDigitsAtAll_mapsWholeCallsignToBothCarrierAndFlightNumber() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "GLIDER", "EGLL", AIRPORT, 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> result = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(result).isPresent();
        FlightEventPayload payload = result.get();
        assertThat(payload.carrier()).isEqualTo("GLIDER");
        assertThat(payload.flightNumber()).isEqualTo("GLIDER");
    }

    @Test
    void externalId_isStablePerCallsignDirectionAndDate_forReIngestionDedup() {
        OpenSkyFlightRecord record = new OpenSkyFlightRecord(
                "UAE202", "EGLL", AIRPORT, 1_700_000_000L, 1_700_010_000L);

        Optional<FlightEventPayload> first = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);
        Optional<FlightEventPayload> second = OpenSkyFlightMapper.map(
                record, OpenSkyFlightMapper.Direction.ARRIVAL, AIRPORT);

        assertThat(first.get().externalId()).isEqualTo(second.get().externalId());
    }
}
