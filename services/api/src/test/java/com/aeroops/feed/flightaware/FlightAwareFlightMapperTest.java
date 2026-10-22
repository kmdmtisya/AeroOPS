package com.aeroops.feed.flightaware;

import com.aeroops.feed.ProviderFlightRecord;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pure-function tests for the FlightAware -> ProviderFlightRecord mapping — no Spring
 * context, no network, matching the role OpenSkyFlightMapperTest plays for OpenSky.
 */
class FlightAwareFlightMapperTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode airport(String code) {
        return TextNode.valueOf(code);
    }

    private static JsonNode airportObject(String icao) {
        return JSON.createObjectNode().put("code_icao", icao);
    }

    @Test
    void fullRecord_mapsEveryField() {
        FlightAwareFlightRecord record = new FlightAwareFlightRecord(
                "FA123", "UAE202", "UAE202", "UAE202", "UAE", "EK", "202",
                List.of("EK9202", "QF2202"), "A6-EOA", "B77W",
                airport("EGLL"), airport("OMDB"),
                "5", "1 - Concourse A",
                "22", "A6",
                "2026-01-01T10:00:00Z", "2026-01-01T10:05:00Z", "2026-01-01T10:03:00Z",
                "2026-01-01T10:20:00Z", null, null,
                null, null, "2026-01-01T20:00:00Z",
                null, null, "2026-01-01T20:10:00Z",
                "Landed", false, false);

        Optional<ProviderFlightRecord> result = FlightAwareFlightMapper.map(record);

        assertThat(result).isPresent();
        ProviderFlightRecord mapped = result.get();
        assertThat(mapped.provider()).isEqualTo("FLIGHTAWARE");
        assertThat(mapped.providerFlightId()).isEqualTo("FA123");
        assertThat(mapped.airlineIata()).isEqualTo("EK");
        assertThat(mapped.airlineIcao()).isEqualTo("UAE");
        assertThat(mapped.flightNumber()).isEqualTo("202");
        assertThat(mapped.callsign()).isEqualTo("UAE202");
        assertThat(mapped.codeshares()).containsExactly("EK9202", "QF2202");
        assertThat(mapped.origin()).isEqualTo("EGLL");
        assertThat(mapped.destination()).isEqualTo("OMDB");
        assertThat(mapped.aircraftRegistration()).isEqualTo("A6-EOA");
        assertThat(mapped.aircraftType()).isEqualTo("B77W");
        assertThat(mapped.originGate()).isEqualTo("22");
        assertThat(mapped.destinationGate()).isEqualTo("A6");
        assertThat(mapped.actualOut()).isNotNull();
        assertThat(mapped.actualOn()).isNotNull();
        assertThat(mapped.actualIn()).isNotNull();
        assertThat(mapped.cancelled()).isFalse();
    }

    @Test
    void record_withNestedAirportObjectShape_isAlsoHandled() {
        FlightAwareFlightRecord record = blankRecord("FA999", airportObject("OMDB"), airportObject("EGLL"));

        Optional<ProviderFlightRecord> result = FlightAwareFlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().origin()).isEqualTo("OMDB");
        assertThat(result.get().destination()).isEqualTo("EGLL");
    }

    @Test
    void record_withNoIdentifierAtAll_isSkipped() {
        FlightAwareFlightRecord record = blankRecord(null, airport("EGLL"), airport("OMDB"));

        Optional<ProviderFlightRecord> result = FlightAwareFlightMapper.map(record);

        assertThat(result).isEmpty();
    }

    @Test
    void record_withNoOrigin_isSkipped() {
        FlightAwareFlightRecord record = blankRecord("FA1", null, airport("OMDB"));

        Optional<ProviderFlightRecord> result = FlightAwareFlightMapper.map(record);

        assertThat(result).isEmpty();
    }

    @Test
    void record_withMissingAirlineAircraftFields_stillMapsWithNulls_notSkipped() {
        FlightAwareFlightRecord record = blankRecord("FA2", airport("EGLL"), airport("OMDB"));

        Optional<ProviderFlightRecord> result = FlightAwareFlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().aircraftRegistration()).isNull();
        assertThat(result.get().aircraftType()).isNull();
        assertThat(result.get().originGate()).isNull();
    }

    @Test
    void cancelledAndDivertedFlags_arePreserved() {
        FlightAwareFlightRecord base = blankRecord("FA3", airport("EGLL"), airport("OMDB"));
        FlightAwareFlightRecord record = new FlightAwareFlightRecord(
                base.faFlightId(), base.ident(), base.identIcao(), base.identIata(),
                base.operatorIcao(), base.operatorIata(), base.flightNumber(), base.codeshares(),
                base.registration(), base.aircraftType(), base.origin(), base.destination(),
                base.terminalOrigin(), base.terminalDestination(), base.gateOrigin(), base.gateDestination(),
                base.scheduledOut(), base.estimatedOut(), base.actualOut(),
                base.scheduledOff(), base.estimatedOff(), base.actualOff(),
                base.scheduledOn(), base.estimatedOn(), base.actualOn(),
                base.scheduledIn(), base.estimatedIn(), base.actualIn(),
                "Cancelled", true, true);

        Optional<ProviderFlightRecord> result = FlightAwareFlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().cancelled()).isTrue();
        assertThat(result.get().diverted()).isTrue();
    }

    @Test
    void unparseableTimestamp_isTreatedAsMissing_notThrown() {
        FlightAwareFlightRecord base = blankRecord("FA4", airport("EGLL"), airport("OMDB"));
        FlightAwareFlightRecord record = new FlightAwareFlightRecord(
                base.faFlightId(), base.ident(), base.identIcao(), base.identIata(),
                base.operatorIcao(), base.operatorIata(), base.flightNumber(), base.codeshares(),
                base.registration(), base.aircraftType(), base.origin(), base.destination(),
                base.terminalOrigin(), base.terminalDestination(), base.gateOrigin(), base.gateDestination(),
                "not-a-timestamp", null, null,
                null, null, null, null, null, null, null, null, null,
                null, false, false);

        Optional<ProviderFlightRecord> result = FlightAwareFlightMapper.map(record);

        assertThat(result).isPresent();
        assertThat(result.get().scheduledOut()).isNull();
    }

    private static FlightAwareFlightRecord blankRecord(String faFlightId, JsonNode origin, JsonNode destination) {
        return new FlightAwareFlightRecord(
                faFlightId, faFlightId, null, null, null, null, null, List.of(),
                null, null, origin, destination,
                null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                null, false, false);
    }
}
