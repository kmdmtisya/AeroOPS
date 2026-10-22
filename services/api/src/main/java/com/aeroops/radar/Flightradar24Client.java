package com.aeroops.radar;

import java.util.List;

public interface Flightradar24Client {

    /** Never throws — any failure is logged and treated as an empty result, same
     * "one bad call never breaks the page" convention as OpenSkyFlightClient/
     * FlightAwareClient. */
    List<Flightradar24PositionRecord> fetchLivePositions(String bounds);
}
