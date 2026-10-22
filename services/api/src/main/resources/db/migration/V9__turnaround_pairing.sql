-- New domain concept, no prior precedent in this schema: pairing an inbound flight with
-- a subsequent outbound flight of the same aircraft (by registration) so a real turnaround
-- duration can be computed. See com.aeroops.turnarounds.TurnaroundPairingService and
-- docs/AEROOPS_EXECUTION_PLAN_PHASE7.md for the full writeup.
--
-- Pairings are proposals, not automatic assignments — status starts at PROPOSED and an
-- authorized user must CONFIRM, REJECT, or UNLINK (if later found wrong) one, matching
-- the project's existing "no auto-assignment, human resolves" rule already established
-- for stand assignment (see stand_assignment's own "never auto-assigned" convention).
CREATE TABLE turnaround_pairing (
    id                    UUID PRIMARY KEY,
    tenant_id             VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    inbound_flight_id     UUID         NOT NULL REFERENCES flight_leg(id),
    outbound_flight_id    UUID         NOT NULL REFERENCES flight_leg(id),
    aircraft_registration VARCHAR(16)  NOT NULL,
    airport_icao          VARCHAR(8)   NOT NULL,
    status                VARCHAR(32)  NOT NULL DEFAULT 'PROPOSED',
    confirmed_by          VARCHAR(128),
    confirmed_at          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- One pairing per ordered (inbound, outbound) pair per tenant — re-running the pairing
    -- pass after another FlightAware sync must not create duplicate PROPOSED rows for the
    -- same two flights.
    CONSTRAINT uq_turnaround_pairing_flights UNIQUE (tenant_id, inbound_flight_id, outbound_flight_id)
);

CREATE INDEX ix_turnaround_pairing_tenant_status ON turnaround_pairing (tenant_id, status);

-- Lets a created Turnaround reference the pairing that triggered it (set only when a
-- pairing is confirmed via TurnaroundPairingService.confirm, never by the pre-existing
-- manual "Start turnaround" flow, which has no pairing to reference).
ALTER TABLE turnaround ADD COLUMN pairing_id UUID REFERENCES turnaround_pairing(id);
