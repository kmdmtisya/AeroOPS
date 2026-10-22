package com.aeroops.feed.flightaware;

import java.util.List;

/** Seam between {@link FlightAwareFeedScheduler} and the real network call — lets
 * FlightAwareFeedSchedulerTest substitute canned responses instead of calling the real,
 * usage-billed AeroAPI (unlike OpenSky, FlightAware has no free sandbox tier). */
public interface FlightAwareClient {

    List<FlightAwareFlightRecord> fetchAirportFlights(String airportIcao, int importWindowHours);
}
