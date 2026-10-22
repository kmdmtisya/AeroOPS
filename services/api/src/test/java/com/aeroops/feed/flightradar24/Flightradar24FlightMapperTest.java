package com.aeroops.feed.flightradar24;

import com.aeroops.feed.ProviderFlightRecord;
import com.aeroops.radar.Flightradar24PositionRecord;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pure-function tests for the Flightradar24 live-position -> ProviderFlightRecord
 * mapping — no Spring context, no network, mirroring OpenSkyFlightMapperTest's role.
 */
class Flightradar24FlightMapperTest {

    /** Named-parameter helper over the 22-field raw record, to keep each test's intent
     * readable and avoid miscounting positional constructor arguments. */
    private static Flightradar24PositionRecord positionRecord(
            String fr24Id, String flight, String callsign, Double lat, Double lon,
            String origIcao, String destIcao, String reg, String type,
            String operatingAs, String paintedAs, String eta, String timestamp, String source) {
        return new Flightradar24PositionRecord(
                fr24Id, flight, callsign, lat, lon, null, null, null, null, null,
                timestamp, source, null, type, reg, paintedAs, operatingAs,
                null, origIcao, null, destIcao, eta);
    }

    @Test
    void fullRecord_mapsCarrierAndNumberFromFlightField() {
        Flightradar24PositionRecord record = positionRecord(
                "333ca4a2", "SK7679", "SAS7679", 35.0, -7.0, "ESSA", "GCFV", "EI-SIN", "A20N",
                "SL", "SAS", "2023-12-15T14:47:28Z", "2026-10-22T11:34:58Z", "ADSB");

        Optional<ProviderFlightRecord> result = Flightradar24FlightMapper.map(record);

        assertThat(result).isPresent();
        ProviderFlightRecord r = result.get();
        assertThat(r.provider()).isEqualTo("FLIGHTRADAR24");
        assertThat(r.providerFlightId()).isEqualTo("FR24-333ca4a2");
        assertThat(r.callsign()).isEqualTo("SAS7679");
        assertThat(r.flightNumber()).isEqualTo("7679");
        assertThat(r.airlineIcao()).isEqualTo("SL");
        assertThat(r.origin()).isEqualTo("ESSA");
        assertThat(r.destination()).isEqualTo("GCFV");
        assertThat(r.aircraftRegistration()).isEqualTo("EI-SIN");
        assertThat(r.aircraftType()).isEqualTo("A20N");
        assertThat(r.originTerminal()).isNull();
        assertThat(r.originGate()).isNull();
        assertThat(r.estimatedOn()).isEqualTo(Instant.parse("2023-12-15T14:47:28Z"));
        assertThat(r.sourceTimestamp()).isEqualTo(Instant.parse("2026-10-22T11:34:58Z"));
        assertThat(r.status()).isEqualTo("ADSB");
        assertThat(r.cancelled()).isFalse();
        assertThat(r.diverted()).isFalse();
    }

    @Test
    void missingOperatingAs_fallsBackToPaintedAs() {
        Flightradar24PositionRecord record = positionRecord(
                "id", "SK7679", "SAS7679", 1.0, 2.0, "ESSA", "GCFV", null, null,
                null, "SAS", null, null, null);

        Optional<ProviderFlightRecord> result = Flightradar24FlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().airlineIcao()).isEqualTo("SAS");
    }

    @Test
    void missingFlightField_fallsBackToCallsignForBothCarrierSplitAndIdentity() {
        Flightradar24PositionRecord record = positionRecord(
                "id", null, "UAE202", 1.0, 2.0, "OMDB", "EGLL", null, null,
                null, null, null, null, null);

        Optional<ProviderFlightRecord> result = Flightradar24FlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().callsign()).isEqualTo("UAE202");
        assertThat(result.get().flightNumber()).isEqualTo("202");
    }

    @Test
    void unsplittableIdentifier_fallsBackToWholeValueForBothCarrierAndNumber() {
        Flightradar24PositionRecord record = positionRecord(
                "id", "N12345", null, 1.0, 2.0, "OMDB", "EGLL", null, null,
                null, null, null, null, null);

        Optional<ProviderFlightRecord> result = Flightradar24FlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().flightNumber()).isEqualTo("N12345");
    }

    @Test
    void missingFlightAndCallsign_isSkipped() {
        Flightradar24PositionRecord record = positionRecord(
                "id", null, null, 1.0, 2.0, "OMDB", "EGLL", null, null,
                null, null, null, null, null);

        assertThat(Flightradar24FlightMapper.map(record)).isEmpty();
    }

    @Test
    void missingOrigin_isSkipped() {
        Flightradar24PositionRecord record = positionRecord(
                "id", "SK7679", "SAS7679", 1.0, 2.0, null, "GCFV", null, null,
                null, null, null, null, null);

        assertThat(Flightradar24FlightMapper.map(record)).isEmpty();
    }

    @Test
    void missingDestination_isSkipped() {
        Flightradar24PositionRecord record = positionRecord(
                "id", "SK7679", "SAS7679", 1.0, 2.0, "ESSA", null, null, null,
                null, null, null, null, null);

        assertThat(Flightradar24FlightMapper.map(record)).isEmpty();
    }

    @Test
    void blankEta_mapsToNullWithoutThrowing() {
        Flightradar24PositionRecord record = positionRecord(
                "id", "SK7679", "SAS7679", 1.0, 2.0, "ESSA", "GCFV", null, null,
                null, null, "", null, null);

        Optional<ProviderFlightRecord> result = Flightradar24FlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().estimatedOn()).isNull();
    }

    @Test
    void malformedEta_mapsToNullRatherThanThrowing() {
        Flightradar24PositionRecord record = positionRecord(
                "id", "SK7679", "SAS7679", 1.0, 2.0, "ESSA", "GCFV", null, null,
                null, null, "not-a-timestamp", null, null);

        Optional<ProviderFlightRecord> result = Flightradar24FlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().estimatedOn()).isNull();
    }
}
