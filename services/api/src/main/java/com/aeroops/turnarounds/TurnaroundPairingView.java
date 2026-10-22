package com.aeroops.turnarounds;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * API projection of a TurnaroundPairing, enriched with the computed actual duration (or an
 * explicit reason it's unavailable) — see {@link TurnaroundPairingService#actualTurnaroundDuration}.
 * {@code actualDurationMinutes} is null whenever either flight is missing its actual
 * on/off-block time; {@code unavailableReason} names which one, per the request's "show
 * Unavailable / Needs confirmation with the reason" instruction — never a blank or a
 * fabricated number.
 */
public record TurnaroundPairingView(
        UUID id,
        UUID inboundFlightId,
        UUID outboundFlightId,
        String aircraftRegistration,
        String airportIcao,
        String status,
        String confirmedBy,
        Instant confirmedAt,
        Long actualDurationMinutes,
        String unavailableReason
) {

    public static TurnaroundPairingView from(TurnaroundPairing pairing, Duration actualDuration, String unavailableReason) {
        return new TurnaroundPairingView(
                pairing.getId(),
                pairing.getInboundFlightId(),
                pairing.getOutboundFlightId(),
                pairing.getAircraftRegistration(),
                pairing.getAirportIcao(),
                pairing.getStatus(),
                pairing.getConfirmedBy(),
                pairing.getConfirmedAt(),
                actualDuration != null ? actualDuration.toMinutes() : null,
                actualDuration != null ? null : unavailableReason
        );
    }
}
