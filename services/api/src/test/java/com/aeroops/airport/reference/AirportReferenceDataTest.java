package com.aeroops.airport.reference;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AirportReferenceDataTest {

    private final AirportReferenceData referenceData = new AirportReferenceData();

    @Test
    void knownCode_resolvesToRealCityAndCountry() {
        AirportInfo info = referenceData.lookup("EGLL");

        assertThat(info.icaoCode()).isEqualTo("EGLL");
        assertThat(info.city()).isEqualTo("London");
        assertThat(info.country()).isEqualTo("United Kingdom");
        assertThat(info.name()).isEqualTo("London Heathrow Airport");
    }

    @Test
    void lookupIsCaseInsensitive() {
        assertThat(referenceData.lookup("egll").city()).isEqualTo("London");
    }

    @Test
    void unknownCode_resolvesHonestly_neverAFabricatedGuess() {
        AirportInfo info = referenceData.lookup("ZZZZ");

        assertThat(info.icaoCode()).isEqualTo("ZZZZ");
        assertThat(info.city()).isNull();
        assertThat(info.country()).isNull();
        assertThat(info.name()).isNull();
    }

    @Test
    void nullCode_resolvesHonestly_doesNotThrow() {
        AirportInfo info = referenceData.lookup(null);

        assertThat(info.icaoCode()).isNull();
        assertThat(info.city()).isNull();
    }

    @Test
    void dxbItself_isCovered() {
        AirportInfo info = referenceData.lookup("OMDB");

        assertThat(info.city()).isEqualTo("Dubai");
        assertThat(info.country()).isEqualTo("United Arab Emirates");
    }
}
