package com.aeroops;

import com.aeroops.feed.SimulatedFeedProperties;
import com.aeroops.feed.flightaware.FlightAwareFeedProperties;
import com.aeroops.feed.flightradar24.Flightradar24FeedProperties;
import com.aeroops.feed.opensky.OpenSkyFeedProperties;
import com.aeroops.radar.Flightradar24Properties;
import com.aeroops.risk.RiskThresholdsProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({SimulatedFeedProperties.class, RiskThresholdsProperties.class,
        OpenSkyFeedProperties.class, FlightAwareFeedProperties.class, Flightradar24Properties.class,
        Flightradar24FeedProperties.class})
public class ApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiApplication.class, args);
    }
}
