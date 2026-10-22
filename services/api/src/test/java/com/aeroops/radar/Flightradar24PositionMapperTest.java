package com.aeroops.radar;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pure-function tests for the Flightradar24 JSON -> LivePositionView mapping — no Spring
 * context, no network, matching OpenSkyFlightMapperTest's role for its own provider.
 */
class Flightradar24PositionMapperTest {

    private static Flightradar24PositionRecord fullRecord() {
        return new Flightradar24PositionRecord(
                "333ca4a2", "SK7679", "SAS7679", 35.34722, -7.90277, 219, 37000, 440, 64,
                "0734", "2026-10-22T11:34:58Z", "ADSB", "4CAD41", "A20N", "EI-SIN", "SAS",
                "SL", "ARN", "ESSA", "FUE", "GCFV", "2023-12-15T14:47:28Z");
    }

    @Test
    void fullRecord_mapsEveryFieldIncludingOperatingAsAirline() {
        Optional<LivePositionView> result = Flightradar24PositionMapper.map(fullRecord());

        assertThat(result).isPresent();
        LivePositionView view = result.get();
        assertThat(view.id()).isEqualTo("333ca4a2");
        assertThat(view.callsign()).isEqualTo("SAS7679");
        assertThat(view.flightNumber()).isEqualTo("SK7679");
        assertThat(view.registration()).isEqualTo("EI-SIN");
        assertThat(view.aircraftType()).isEqualTo("A20N");
        assertThat(view.airlineIcao()).isEqualTo("SL");
        assertThat(view.lat()).isEqualTo(35.34722);
        assertThat(view.lon()).isEqualTo(-7.90277);
        assertThat(view.headingDegrees()).isEqualTo(219);
        assertThat(view.altitudeFt()).isEqualTo(37000);
        assertThat(view.groundSpeedKt()).isEqualTo(440);
        assertThat(view.verticalSpeedFpm()).isEqualTo(64);
        assertThat(view.originIcao()).isEqualTo("ESSA");
        assertThat(view.destinationIcao()).isEqualTo("GCFV");
        assertThat(view.lastUpdatedAt()).isEqualTo(Instant.parse("2026-10-22T11:34:58Z"));
        assertThat(view.eta()).isEqualTo(Instant.parse("2023-12-15T14:47:28Z"));
        assertThat(view.source()).isEqualTo("ADSB");
    }

    @Test
    void missingOperatingAs_fallsBackToPaintedAs() {
        Flightradar24PositionRecord record = new Flightradar24PositionRecord(
                "id", "flight", "call", 1.0, 2.0, null, null, null, null, null, null, "ESTIMATED",
                "hex", null, null, "PAINTED", null, null, null, null, null, null);

        Optional<LivePositionView> result = Flightradar24PositionMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().airlineIcao()).isEqualTo("PAINTED");
    }

    @Test
    void missingLat_isSkipped() {
        Flightradar24PositionRecord record = new Flightradar24PositionRecord(
                "id", null, null, null, 2.0, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null);

        assertThat(Flightradar24PositionMapper.map(record)).isEmpty();
    }

    @Test
    void missingLon_isSkipped() {
        Flightradar24PositionRecord record = new Flightradar24PositionRecord(
                "id", null, null, 1.0, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null);

        assertThat(Flightradar24PositionMapper.map(record)).isEmpty();
    }

    @Test
    void blankTimestampAndEta_mapToNullWithoutThrowing() {
        Flightradar24PositionRecord record = new Flightradar24PositionRecord(
                "id", null, null, 1.0, 2.0, null, null, null, null, null, "", "ADSB",
                null, null, null, null, null, null, null, null, null, "");

        Optional<LivePositionView> result = Flightradar24PositionMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().lastUpdatedAt()).isNull();
        assertThat(result.get().eta()).isNull();
    }

    @Test
    void malformedTimestamp_mapsToNullRatherThanThrowing() {
        Flightradar24PositionRecord record = new Flightradar24PositionRecord(
                "id", null, null, 1.0, 2.0, null, null, null, null, null, "not-a-timestamp",
                "ADSB", null, null, null, null, null, null, null, null, null, null);

        Optional<LivePositionView> result = Flightradar24PositionMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().lastUpdatedAt()).isNull();
    }
}
