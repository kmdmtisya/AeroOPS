package com.aeroops.feed.opensky;

import java.util.List;

/** Seam between {@link OpenSkyFeedScheduler} and the real network call — lets
 * OpenSkyFeedSchedulerTest substitute canned responses instead of calling the real OpenSky
 * API (which needs real credentials, costs credit quota, and is not deterministic). */
public interface OpenSkyFlightClient {

    List<OpenSkyFlightRecord> fetchArrivals(String airportIcao);

    List<OpenSkyFlightRecord> fetchDepartures(String airportIcao);
}
