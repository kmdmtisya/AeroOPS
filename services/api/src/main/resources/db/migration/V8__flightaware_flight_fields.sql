-- Adds airline/aircraft/gate/terminal/OFF-ON fields to flight_leg, needed for the
-- FlightAware AeroAPI adapter (com.aeroops.feed.flightaware) — see
-- docs/AEROOPS_EXECUTION_PLAN_PHASE7.md for the full feature writeup and the "field names
-- are a best-effort, unverified hypothesis against FlightAware's login-gated API reference"
-- caveat that applies to everything this adapter populates.
--
-- Purely additive and nullable, matching this project's existing migration convention
-- (e.g. V3/V4/V5's "safe to add without a default" reasoning) — flight_leg already has
-- real rows (seeded + ingested), so every new column must tolerate NULL for them.
--
-- OUT/OFF/ON/IN mapping (airline-ops convention, carried through the whole stack):
--   OUT = off-block from the gate   -> existing scheduled/estimated/actual_off_block (unchanged)
--   IN  = on-block at the gate      -> existing scheduled/estimated/actual_on_block  (unchanged)
--   OFF = wheels-up / takeoff       -> new *_takeoff columns below
--   ON  = wheels-down / landing     -> new *_landing columns below
-- OFF/ON are genuinely new concepts for this schema; OUT/IN already existed as
-- off_block/on_block and are NOT renamed or duplicated here.
ALTER TABLE flight_leg ADD COLUMN airline_name VARCHAR(128);
ALTER TABLE flight_leg ADD COLUMN airline_iata VARCHAR(8);
ALTER TABLE flight_leg ADD COLUMN airline_icao VARCHAR(8);
ALTER TABLE flight_leg ADD COLUMN callsign VARCHAR(16);
-- Comma-separated flight-number strings, not a real array/JSON column — a documented
-- simplification (see docs/AEROOPS_EXECUTION_PLAN_PHASE7.md) rather than a schema decision
-- made lightly; revisit if codeshare data ever needs independent querying.
ALTER TABLE flight_leg ADD COLUMN codeshares TEXT;

ALTER TABLE flight_leg ADD COLUMN aircraft_registration VARCHAR(16);
ALTER TABLE flight_leg ADD COLUMN aircraft_type VARCHAR(16);

-- Flight-level descriptive fields only — deliberately NOT linked to the Stand/StandAssignment
-- system of record. A reported "gate D1" and an assigned "stand D1" remain two independent
-- facts unless a future, explicit airport-configuration mapping is built; this schema does
-- not assume they are the same resource.
ALTER TABLE flight_leg ADD COLUMN origin_terminal VARCHAR(48);
ALTER TABLE flight_leg ADD COLUMN destination_terminal VARCHAR(48);
ALTER TABLE flight_leg ADD COLUMN origin_gate VARCHAR(16);
ALTER TABLE flight_leg ADD COLUMN destination_gate VARCHAR(16);

ALTER TABLE flight_leg ADD COLUMN scheduled_takeoff TIMESTAMPTZ;
ALTER TABLE flight_leg ADD COLUMN estimated_takeoff TIMESTAMPTZ;
ALTER TABLE flight_leg ADD COLUMN actual_takeoff TIMESTAMPTZ;
ALTER TABLE flight_leg ADD COLUMN scheduled_landing TIMESTAMPTZ;
ALTER TABLE flight_leg ADD COLUMN estimated_landing TIMESTAMPTZ;
ALTER TABLE flight_leg ADD COLUMN actual_landing TIMESTAMPTZ;

ALTER TABLE flight_leg ADD COLUMN provider_status VARCHAR(32);
ALTER TABLE flight_leg ADD COLUMN cancelled BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE flight_leg ADD COLUMN diverted BOOLEAN NOT NULL DEFAULT false;

-- Field-ownership guard: a comma-separated list of column names (using this payload's
-- field names, e.g. "aircraftRegistration,originGate") that FlightLeg.applyProviderUpdate
-- must never overwrite, regardless of what a later sync reports — the literal mechanism
-- for "external feeds cannot silently overwrite authorized manual corrections." No UI
-- writes this yet (no manual-correction screen exists anywhere in this app today); the
-- column and the skip logic exist now so a future correction UI has something to set.
ALTER TABLE flight_leg ADD COLUMN locked_fields TEXT;
