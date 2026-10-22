package com.aeroops.feed;

import com.aeroops.flights.FlightEventPayload;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * The one place that turns a provider-agnostic {@link ProviderFlightRecord} into this
 * system's actual ingestion contract, {@link FlightEventPayload} — shared by every
 * real-world adapter (see {@link ProviderFlightRecord}'s javadoc). Pure, static, no
 * Spring/network/DB, matching the pattern already established by {@code
 * com.aeroops.feed.opensky.OpenSkyFlightMapper}.
 */
public final class ProviderFlightRecordMapper {

    private ProviderFlightRecordMapper() {
    }

    public static FlightEventPayload toPayload(ProviderFlightRecord record) {
        String carrier = firstNonBlank(record.airlineIata(), record.airlineIcao(), record.callsign());
        LocalDate serviceDate = deriveServiceDate(record);
        String lifecycle = deriveLifecycle(record);

        return new FlightEventPayload(
                record.providerFlightId(),
                carrier,
                record.flightNumber() != null ? record.flightNumber() : record.callsign(),
                serviceDate,
                record.origin(),
                record.destination(),
                record.scheduledIn(),
                record.estimatedIn(),
                record.actualIn(),
                record.scheduledOut(),
                record.estimatedOut(),
                record.actualOut(),
                lifecycle,
                record.airlineName(),
                record.airlineIata(),
                record.airlineIcao(),
                record.callsign(),
                record.codeshares(),
                record.aircraftRegistration(),
                record.aircraftType(),
                record.originTerminal(),
                record.destinationTerminal(),
                record.originGate(),
                record.destinationGate(),
                record.scheduledOff(),
                record.estimatedOff(),
                record.actualOff(),
                record.scheduledOn(),
                record.estimatedOn(),
                record.actualOn(),
                record.status(),
                record.cancelled(),
                record.diverted()
        );
    }

    /**
     * This system's {@code lifecycle} enum (SCHEDULED/INBOUND/ON_BLOCK/TURNAROUND/READY/
     * OFF_BLOCK/CANCELLED) has no direct provider equivalent — derived here from whichever
     * actual timestamps are present, newest-known-event first. A flight with both actual
     * IN and actual OUT is treated as already departed again (OFF_BLOCK) rather than
     * guessing a mid-turnaround state the provider never reported.
     */
    private static String deriveLifecycle(ProviderFlightRecord record) {
        if (record.cancelled()) return "CANCELLED";
        if (record.actualOut() != null) return "OFF_BLOCK";
        if (record.actualIn() != null) return "TURNAROUND";
        if (record.actualOn() != null || record.actualOff() != null) return "INBOUND";
        return "SCHEDULED";
    }

    /** The service date a flight "belongs to" — the date of whichever time is earliest-known,
     * since that's the one most likely to already be populated for a flight still inbound. */
    private static LocalDate deriveServiceDate(ProviderFlightRecord record) {
        Instant reference = firstNonNull(
                record.scheduledOut(), record.actualOut(), record.estimatedOut(),
                record.scheduledIn(), record.actualIn(), record.estimatedIn(),
                record.sourceTimestamp());
        return reference != null ? reference.atZone(ZoneOffset.UTC).toLocalDate() : LocalDate.now(ZoneOffset.UTC);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }

    @SafeVarargs
    private static <T> T firstNonNull(T... values) {
        for (T v : values) {
            if (v != null) return v;
        }
        return null;
    }
}
