package com.aeroops.airport.reference;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test — AirportReferenceData loads from a bundled classpath resource with no
 * Spring/DB dependency, so this needs no Spring context, same as AirportReferenceDataTest. */
class AirportReferenceControllerTest {

    private final AirportReferenceController controller = new AirportReferenceController(new AirportReferenceData());

    @Test
    void knownCode_resolvesCityAndCountry() {
        Map<String, AirportInfo> result = controller.lookup(List.of("OMDB"));

        assertThat(result).containsKey("OMDB");
        assertThat(result.get("OMDB").city()).isNotNull();
    }

    @Test
    void unknownCode_resolvesHonestlyWithNullFields_notFabricated() {
        Map<String, AirportInfo> result = controller.lookup(List.of("ZZZZ"));

        assertThat(result.get("ZZZZ").icaoCode()).isEqualTo("ZZZZ");
        assertThat(result.get("ZZZZ").city()).isNull();
        assertThat(result.get("ZZZZ").name()).isNull();
    }

    @Test
    void lowercaseCode_resolvesCaseInsensitively_keyedByUppercase() {
        Map<String, AirportInfo> result = controller.lookup(List.of("omdb"));

        assertThat(result).containsKey("OMDB");
        assertThat(result.get("OMDB").city()).isNotNull();
    }

    @Test
    void blankCode_isSkipped() {
        Map<String, AirportInfo> result = controller.lookup(List.of("", "  ", "OMDB"));

        assertThat(result).hasSize(1);
        assertThat(result).containsKey("OMDB");
    }

    @Test
    void nullCodes_returnsEmptyMap() {
        assertThat(controller.lookup(null)).isEmpty();
    }
}
