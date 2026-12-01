-- Terminal Work Areas & Aircraft Resource Allocation, part 3 — see V10/V11's header
-- comments and docs/AEROOPS_EXECUTION_PLAN_PHASE10.md.
--
-- Concurrency note (read before touching allocation logic): a Postgres EXCLUDE USING gist
-- constraint was the first design considered for preventing overlapping exclusive
-- allocations at the DB level, but this project's test suite runs against H2 in PostgreSQL
-- compatibility mode (see services/api/src/test/resources/application-test.yml), which does
-- not support btree_gist/EXCLUDE constraints — only real Postgres does, and this project has
-- no Testcontainers setup to test against real Postgres. Real concurrency safety instead
-- comes from AllocationService pessimistic-locking the owning resource/pool row
-- (SELECT ... FOR UPDATE, portable across H2 and Postgres) before checking overlap and
-- inserting — see ResourceRepository.lockForUpdate/ResourcePoolRepository.lockForUpdate and
-- AllocationConcurrencyTest, which proves exactly one of two concurrent conflicting requests
-- succeeds. version below is a separate, narrower guard against two different requests
-- racing to transition the SAME existing allocation row (approve vs cancel, etc.) —
-- optimistic locking is applied here deliberately, matching the one place this codebase
-- already does it (flight_leg.version), not as a blanket rule.
CREATE TABLE allocation (
    id                      UUID PRIMARY KEY,
    tenant_id               VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    visit_id                UUID         NOT NULL REFERENCES aircraft_visit(id),
    requirement_id          UUID REFERENCES requirement(id),
    work_area_instance_id   UUID         NOT NULL REFERENCES work_area_instance(id),
    mode                    VARCHAR(16)  NOT NULL,
    resource_id             UUID REFERENCES resource(id),
    pool_id                 UUID REFERENCES resource_pool(id),
    pool_quantity           INT,
    -- Set only on a NAMED allocation that was created to replace one unit of a POOL
    -- allocation's reserved quantity (spec §4: "if a pooled assignment is fulfilled by named
    -- people, represent that relationship and count the named fulfillment in place of its
    -- pool quantity, never both"). AllocationMetricsService subtracts one unit from the
    -- referenced pool allocation's contribution for every occupying NAMED allocation that
    -- links to it, so replacing pool units with named ones never increases total staffing
    -- (acceptance scenario 7).
    fulfills_pool_allocation_id UUID REFERENCES allocation(id),
    window_start            TIMESTAMPTZ  NOT NULL,
    window_end              TIMESTAMPTZ  NOT NULL,
    service_location        VARCHAR(16)  NOT NULL,
    status                  VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    owner                   VARCHAR(128),
    cancel_reason           VARCHAR(256),
    version                 BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_allocation_tenant_resource ON allocation (tenant_id, resource_id);
CREATE INDEX ix_allocation_tenant_pool ON allocation (tenant_id, pool_id);
CREATE INDEX ix_allocation_tenant_visit ON allocation (tenant_id, visit_id);

-- Actual deployment is the authoritative record for actual-use KPIs (staff-hours, actual
-- on-duty count) — distinct from allocation.status, which only reflects the workflow stage.
-- stand_assignment_id is set only when actual physical presence AT_STAND is confirmed and
-- attributable to one specific stand window (supports towing: a segment always attributes to
-- the stand assignment it evidences, never assumed); null means UNATTRIBUTED, not zero usage.
CREATE TABLE actual_deployment_segment (
    id                      UUID PRIMARY KEY,
    tenant_id               VARCHAR(64)  NOT NULL REFERENCES airport_tenant(id),
    allocation_id           UUID         NOT NULL REFERENCES allocation(id),
    actual_start            TIMESTAMPTZ  NOT NULL,
    actual_end              TIMESTAMPTZ,
    confirmation_source     VARCHAR(64)  NOT NULL,
    service_location        VARCHAR(16)  NOT NULL,
    stand_assignment_id     UUID REFERENCES stand_assignment(id),
    version                 BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_actual_segment_tenant_allocation ON actual_deployment_segment (tenant_id, allocation_id);
