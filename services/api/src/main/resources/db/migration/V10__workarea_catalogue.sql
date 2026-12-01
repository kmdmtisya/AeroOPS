-- Terminal Work Areas & Aircraft Resource Allocation (see
-- docs/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md and
-- docs/AEROOPS_EXECUTION_PLAN_PHASE10.md). This migration adds the work-area master
-- catalogue and its configurable terminal/shared instances — the functional hierarchy the
-- spec requires kept separate from the physical airport->terminal->stand hierarchy already
-- modeled by airport_tenant/stand.
--
-- work_area_master holds the 33 unique supplied source codes (EKPAXSVCS de-duplicated) as
-- an immutable-id, editable-label catalogue entry. Per the spec, most definitions remain
-- unverified business vocabulary, not confirmed facts — description_status tracks that
-- explicitly so the UI never implies more certainty than is actually known.
CREATE TABLE work_area_master (
    id                  UUID PRIMARY KEY,
    source_code         VARCHAR(64)  NOT NULL,
    display_label       VARCHAR(128) NOT NULL,
    aliases             VARCHAR(256),
    description_status  VARCHAR(32)  NOT NULL DEFAULT 'UNVERIFIED',
    active              BOOLEAN      NOT NULL DEFAULT true,
    effective_from      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    effective_to        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Re-running the catalogue seed must be harmless (acceptance scenario 1) — upsert by
    -- source_code, never insert a duplicate row for the same supplied code.
    CONSTRAINT uq_work_area_master_source_code UNIQUE (source_code)
);

-- A work-area master can be enabled at several terminals, as a shared/centralized instance
-- (physically off any one terminal), or as an off-airport instance (e.g. city check-in) —
-- scope distinguishes these rather than forcing every instance into a fictitious terminal.
CREATE TABLE work_area_instance (
    id              UUID PRIMARY KEY,
    tenant_id       VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    master_id       UUID         NOT NULL REFERENCES work_area_master(id),
    scope           VARCHAR(16)  NOT NULL,
    terminal        VARCHAR(32),
    organization    VARCHAR(128),
    service_mode    VARCHAR(32),
    active          BOOLEAN      NOT NULL DEFAULT true,
    effective_from  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    effective_to    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_work_area_instance_tenant_master ON work_area_instance (tenant_id, master_id);
CREATE INDEX ix_work_area_instance_tenant_terminal ON work_area_instance (tenant_id, terminal);

-- Permitted resource roles/skills/equipment types/service modes per instance — what an
-- instance is actually allowed to be staffed with, used by allocation validation to reject
-- an out-of-scope role rather than silently accepting it.
CREATE TABLE work_area_capability (
    id             UUID PRIMARY KEY,
    instance_id    UUID         NOT NULL REFERENCES work_area_instance(id),
    role_or_type   VARCHAR(64)  NOT NULL,
    resource_kind  VARCHAR(16)  NOT NULL,
    service_mode   VARCHAR(32),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_work_area_capability UNIQUE (instance_id, role_or_type, resource_kind)
);
