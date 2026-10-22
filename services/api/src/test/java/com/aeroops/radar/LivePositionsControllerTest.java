package com.aeroops.radar;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Plain unit test (no Spring context needed — the controller's only two dependencies are
 * trivially mockable/constructible), mirroring how OpenSkyFeedSchedulerTest/
 * FlightAwareFeedSchedulerTest cover their own disabled/no-credentials/success paths.
 */
class LivePositionsControllerTest {

    private final Flightradar24Client client = mock(Flightradar24Client.class);
    private Flightradar24Properties properties;
    private LivePositionsController controller;

    @BeforeEach
    void setUp() {
        properties = new Flightradar24Properties();
        controller = new LivePositionsController(client, properties);
    }

    private static Flightradar24PositionRecord sampleRecord(String fr24Id) {
        return new Flightradar24PositionRecord(
                fr24Id, "SK7679", "SAS7679", 35.0, -7.0, 219, 37000, 440, 64,
                "0734", "2026-10-22T11:34:58Z", "ADSB", "4CAD41", "A20N", "EI-SIN", "SAS",
                "SL", "ARN", "ESSA", "FUE", "GCFV", null);
    }

    @Test
    void disabled_returnsUnavailableAndNeverCallsClient() {
        properties.setEnabled(false);
        properties.setApiToken("token");

        LivePositionsView view = controller.get();

        assertThat(view.enabled()).isFalse();
        assertThat(view.positions()).isEmpty();
        verifyNoInteractions(client);
    }

    @Test
    void enabledWithNoCredentials_returnsUnavailableAndNeverCallsClient() {
        properties.setEnabled(true);
        properties.setApiToken("");

        LivePositionsView view = controller.get();

        assertThat(view.hasCredentials()).isFalse();
        assertThat(view.positions()).isEmpty();
        verifyNoInteractions(client);
    }

    @Test
    void enabledWithCredentials_mapsClientResults() {
        properties.setEnabled(true);
        properties.setApiToken("token");
        when(client.fetchLivePositions(any())).thenReturn(List.of(sampleRecord("a1")));

        LivePositionsView view = controller.get();

        assertThat(view.enabled()).isTrue();
        assertThat(view.positions()).hasSize(1);
        assertThat(view.positions().get(0).id()).isEqualTo("a1");
        assertThat(view.fetchedAt()).isNotNull();
    }

    @Test
    void unmappableRecordMissingCoordinates_isSkippedNotThrown() {
        properties.setEnabled(true);
        properties.setApiToken("token");
        Flightradar24PositionRecord noCoordinates = new Flightradar24PositionRecord(
                "a2", null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null);
        when(client.fetchLivePositions(any())).thenReturn(List.of(noCoordinates));

        LivePositionsView view = controller.get();

        assertThat(view.positions()).isEmpty();
    }

    @Test
    void secondCallWithinCacheTtl_isServedFromCacheNotRefetched() {
        properties.setEnabled(true);
        properties.setApiToken("token");
        properties.setCacheTtlMs(60_000);
        when(client.fetchLivePositions(any())).thenReturn(List.of(sampleRecord("a3")));

        LivePositionsView first = controller.get();
        LivePositionsView second = controller.get();

        assertThat(second.fetchedAt()).isEqualTo(first.fetchedAt());
        verify(client, times(1)).fetchLivePositions(any());
    }
}
