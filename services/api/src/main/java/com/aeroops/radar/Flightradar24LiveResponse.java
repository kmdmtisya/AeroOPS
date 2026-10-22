package com.aeroops.radar;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Confirmed real response envelope: {@code {"data": [...]}}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Flightradar24LiveResponse(List<Flightradar24PositionRecord> data) {
}
