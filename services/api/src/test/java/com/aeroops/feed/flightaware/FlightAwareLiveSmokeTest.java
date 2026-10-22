package com.aeroops.feed.flightaware;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hits the real, usage-billed FlightAware AeroAPI with a real API key — never runs in a
 * normal {@code mvn test} (and therefore never in CI), satisfying the request's "optional
 * and opt-in so normal CI does not consume API credits." Requires BOTH:
 *
 * <ul>
 *   <li>{@code FLIGHTAWARE_LIVE_SMOKE_TEST=true} — explicit opt-in</li>
 *   <li>{@code FLIGHTAWARE_API_KEY} — a real key, read directly from the environment (not
 *       Spring config) so this class needs no application context at all</li>
 * </ul>
 *
 * <p>This is the one place in the codebase that can actually confirm or refute every
 * "best-effort, unverified" caveat written throughout {@code com.aeroops.feed.flightaware}
 * — see docs/AEROOPS_EXECUTION_PLAN_PHASE7.md. As of this writing no real key has been
 * supplied, so this test has never been run against live traffic; its assertions are
 * deliberately loose (structure, not exact field values) since the real response shape is
 * exactly what's unverified.
 */
@EnabledIfEnvironmentVariable(named = "FLIGHTAWARE_LIVE_SMOKE_TEST", matches = "true")
class FlightAwareLiveSmokeTest {

    @Test
    void fetchAirportFlights_againstRealAeroApi_returnsSomeStructuredResult() {
        String apiKey = System.getenv("FLIGHTAWARE_API_KEY");
        assertThat(apiKey).as("FLIGHTAWARE_API_KEY must be set to run this test").isNotBlank();

        String airportIcao = System.getenv().getOrDefault("FLIGHTAWARE_AIRPORT_ICAO", "OMDB");

        FlightAwareFeedProperties properties = new FlightAwareFeedProperties();
        properties.setApiKey(apiKey);
        properties.setAirportIcao(airportIcao);

        FlightAwareClient client = new FlightAwareClientImpl(properties);
        List<FlightAwareFlightRecord> records = client.fetchAirportFlights(airportIcao, 24);

        // Not asserting a non-empty list: a quiet airport/time window could legitimately
        // return zero flights. The real signal is that the call completed without the
        // adapter swallowing an error into null/empty due to a shape mismatch — inspect
        // stdout/logs for "FlightAware request failed" warnings when running this manually.
        assertThat(records).isNotNull();
        System.out.println("FlightAware live smoke test: fetched " + records.size()
                + " flight record(s) for " + airportIcao
                + ". Inspect them manually to confirm/refute the field-mapping hypothesis in "
                + "FlightAwareFlightRecord/FlightAwareFlightMapper.");
        records.forEach(r -> System.out.println("  " + r));
    }
}
