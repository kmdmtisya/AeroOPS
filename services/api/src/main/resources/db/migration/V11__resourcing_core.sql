-- Terminal Work Areas & Aircraft Resource Allocation, part 2 — see V10's header comment
-- and docs/AEROOPS_EXECUTION_PLAN_PHASE10.md.
--
-- aircraft_visit is a new, deliberately lightweight entity: it anchors allocation/reporting
-- to a specific aircraft's airport visit without duplicating flight_leg or turnaround_pairing.
-- It is created on first access (get-or-create keyed by flight_leg_id), not pre-seeded for
-- every flight. The *_snapshot columns capture the fields that matter for impact review
-- (see AircraftVisitService) at creation/last-acknowledgement time; a live mismatch against
-- the current flight_leg row is what drives the "needs impact review" banner — computed on
-- read, not via an ingestion hook, so this feature cannot destabilize the existing feed
-- pipeline.
CREATE TABLE aircraft_visit (
    id                                UUID PRIMARY KEY,
    tenant_id                         VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    flight_leg_id                     UUID         NOT NULL REFERENCES flight_leg(id),
    pairing_id                        UUID REFERENCES turnaround_pairing(id),
    aircraft_registration_snapshot    VARCHAR(16),
    scheduled_on_block_snapshot       TIMESTAMPTZ,
    origin_terminal_snapshot          VARCHAR(32),
    destination_terminal_snapshot     VARCHAR(32),
    lifecycle                         VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
    acknowledged_at                   TIMESTAMPTZ,
    created_at                        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_aircraft_visit_flight UNIQUE (tenant_id, flight_leg_id)
);

-- Person or equipment identity. No @ManyToOne anywhere in this codebase (see existing
-- entities) — home_work_area_instance_id is a plain FK resolved via repository lookup, like
-- every other cross-entity reference here.
CREATE TABLE resource (
    id                          UUID PRIMARY KEY,
    tenant_id                   VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    kind                        VARCHAR(16)  NOT NULL,
    organization                VARCHAR(128),
    role_or_type                VARCHAR(64)  NOT NULL,
    display_name                VARCHAR(128) NOT NULL,
    qualifications               VARCHAR(256),
    qualification_expiry        TIMESTAMPTZ,
    home_work_area_instance_id  UUID REFERENCES work_area_instance(id),
    active                      BOOLEAN      NOT NULL DEFAULT true,
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_resource_tenant_role ON resource (tenant_id, role_or_type);

-- Homogeneous role/equipment capacity with time-bounded availability — a pool allocation
-- draws from this capacity rather than naming an individual resource (see allocation.mode).
CREATE TABLE resource_pool (
    id                      UUID PRIMARY KEY,
    tenant_id               VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    work_area_instance_id   UUID         NOT NULL REFERENCES work_area_instance(id),
    role_or_type            VARCHAR(64)  NOT NULL,
    capacity                INT          NOT NULL,
    availability_start      TIMESTAMPTZ  NOT NULL,
    availability_end        TIMESTAMPTZ  NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_resource_pool_tenant_instance ON resource_pool (tenant_id, work_area_instance_id);

-- Versioned, explicitly-labelled example workload inputs — never presented as an official
-- staffing standard (acceptance scenario 3 says so directly). demo_fixture stays true until
-- a local owner supplies a real source; the UI must keep showing that provenance.
CREATE TABLE requirement_template (
    id                               UUID PRIMARY KEY,
    tenant_id                        VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    aircraft_category                VARCHAR(32)  NOT NULL,
    service_type                     VARCHAR(32)  NOT NULL,
    work_area_master_id               UUID         NOT NULL REFERENCES work_area_master(id),
    role_or_type                     VARCHAR(64)  NOT NULL,
    quantity                         INT          NOT NULL,
    offset_minutes_from_on_block     INT          NOT NULL,
    duration_minutes                 INT          NOT NULL,
    template_version                 INT          NOT NULL DEFAULT 1,
    demo_fixture                     BOOLEAN      NOT NULL DEFAULT true,
    effective_from                   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    effective_to                     TIMESTAMPTZ,
    created_at                       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_requirement_template_tenant_cat ON requirement_template (tenant_id, aircraft_category, service_type);

-- Generated, per-visit resource requirements. Never generated silently when a flight's
-- times/registration/stand change after the fact — see AircraftVisitService's impact-review
-- handling; requirements are only (re)generated on an explicit request.
CREATE TABLE requirement (
    id                      UUID PRIMARY KEY,
    tenant_id               VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    visit_id                UUID         NOT NULL REFERENCES aircraft_visit(id),
    leg_id                  UUID REFERENCES flight_leg(id),
    task_ref                VARCHAR(64),
    work_area_instance_id   UUID         NOT NULL REFERENCES work_area_instance(id),
    role_or_type            VARCHAR(64)  NOT NULL,
    quantity                INT          NOT NULL,
    window_start            TIMESTAMPTZ  NOT NULL,
    window_end              TIMESTAMPTZ  NOT NULL,
    template_version        INT,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_requirement_tenant_visit ON requirement (tenant_id, visit_id);
