# AeroOps — Execution Plan (Phase 10: Terminal Work Areas & Aircraft Resource Allocation)

**Version:** 1.0 | **Date:** 18 November 2026
**Purpose:** Translate `docs/enhancements/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md`'s request into concrete, ordered engineering tasks against the *actual* repository state, following `AEROOPS_EXECUTION_PLAN_PHASE6.md`–`_PHASE9.md`'s own documentation discipline. This is the largest single addition since Phase 6 (the original portal rebuild): a new work-area master catalogue, configurable terminal/shared instances, resource/requirement/allocation tracking with real concurrency guarantees, actual-deployment reconciliation, KPI reporting, an admin matrix, an Aircraft Resource Board and a Terminal Resource Dashboard.

**Where we are:** Phases 2–9 are complete. This phase adds two new backend packages (`com.aeroops.workarea`, `com.aeroops.resourcing`), three Flyway migrations (V10–V12), four new frontend pages, two new chart components, and 32 new backend tests plus 1 new frontend test file — all additive, with zero regressions to the existing 146 backend / 14 frontend tests.

## Architecture decisions and why

- **No `VisitStandSegment`, no `FlightTerminalAssignment` entity.** The spec explicitly asks to reuse existing entities wherever possible. Stand history already exists as multi-row `StandAssignment` (towing already works); terminal/gate data already exists on `FlightLeg` (Phase 7). Both are read directly rather than duplicated.
- **`AircraftVisit` is new but deliberately thin** — anchored on a primary `flightLegId`, optional `pairingId` into the existing `TurnaroundPairing`, created on first access (get-or-create), never pre-seeded.
- **Impact review is computed on read, not via an ingestion hook.** `AircraftVisit` stores a snapshot (registration, scheduled on-block, terminals) taken at creation/last-acknowledgement; every `GET` compares it against the live `FlightLeg` and reports `needsImpactReview` — zero risk to the existing feed pipeline, and existing allocations are never silently relocated.
- **Concurrency: pessimistic row locks, not a Postgres `EXCLUDE` constraint.** The original design considered a `btree_gist` `EXCLUDE USING gist` constraint for true DB-level exclusivity. Discovered during implementation: this project's test suite runs against **H2 in PostgreSQL-compatibility mode** (`services/api/src/test/resources/application-test.yml`), which does not support `EXCLUDE`/`btree_gist`, and there is no Testcontainers setup to test against real Postgres instead. The portable alternative — `ResourceRepository.lockForUpdate`/`ResourcePoolRepository.lockForUpdate` (`SELECT ... FOR UPDATE`) taken inside the same transaction as the overlap/capacity check and the insert — gives the same real guarantee under both H2 and Postgres. `AllocationConcurrencyTest` proves it with two genuine threads, not just sequential calls.
- **Two different "which statuses count" sets on `Allocation`**, found and fixed during testing: `OCCUPYING_STATUSES` (for conflict/capacity checks — excludes `COMPLETED`, since finished work can't collide with a new proposal) vs. `REPORTING_STATUSES` (for "assigned at time t" — *includes* `COMPLETED`, since a later completion doesn't erase the historical fact that the resource was assigned during its window). The first version of `AllocationMetricsService` used the conflict-oriented set for reporting too and under-counted completed allocations; `AllocationMetricsServiceTest`'s scenario-5 case caught this.
- **Equipment-vs-named accounting is a documented simplification**: `VisitAggregateMetrics.namedEquipmentUnitsByType` only covers NAMED equipment resources. Pooled equipment capacity/usage is still visible in the per-work-area required/assigned/actual numbers; a separate pooled-equipment-by-type rollup is not built (see Open items).
- **Heatmap and Gantt chart components (spec §8) were deprioritized.** `RequiredVsAssignedChart` (horizontal bars) and `DemandCapacityChart` (hourly line) cover the dashboard's primary decisions (where is coverage short, which visits need attention); a hand-rolled heatmap/Gantt were cut to ship a tested, working core rather than two more half-verified visualizations. Tracked as an open item, not silently dropped.

## Progress checklist

- [x] Step 10.1 — Backend: work-area catalogue & instances (`com.aeroops.workarea`)
- [x] Step 10.2 — Backend: resourcing core (`com.aeroops.resourcing`) — visits, resources, pools, requirements, allocations, actual deployment
- [x] Step 10.3 — Backend: KPI/metrics computation
- [x] Step 10.4 — Backend: concurrency correctness (found and fixed the EXCLUDE-vs-H2 issue, and the occupying-vs-reporting status bug)
- [x] Step 10.5 — Frontend: admin matrix, Aircraft Resource Board, visit detail
- [x] Step 10.6 — Frontend: Terminal Resource Dashboard + charts
- [x] Step 10.7 — Tests (backend + frontend)
- [x] Step 10.8 — Live verification against the real dev stack (found and fixed one real bug: the aggregate window ignored ad-hoc allocations)
- [x] Step 10.9 — Docs

---

## Step 10.1 — Backend: work-area catalogue & instances ✅ DONE

- [x] **`V10__workarea_catalogue.sql`** — `work_area_master`, `work_area_instance`, `work_area_capability`. — ✅ _Completed: 2026-11-18_
- [x] **`WorkAreaMaster`/`WorkAreaInstance`/`WorkAreaCapability`** entities, following this codebase's established conventions exactly (UUID PKs via `UUID.randomUUID()`, plain `tenantId` field, `public static final String` status constants, no JPA relationships, private-constructor + static-factory pattern). — ✅ _Completed: 2026-11-18_
- [x] **`WorkAreaCatalogueSeeder`** — idempotent `ApplicationRunner`, seeds all 33 unique supplied codes verbatim (labels/status copied from the spec's own §2 table), `EKPAXSVCS` and `CLC _ LOADCONTROL`'s exact spacing preserved. — ✅ _Completed: 2026-11-18_. Test: `WorkAreaCatalogueSeederTest` — 4/4 passing (33 codes, idempotent re-seed inserts 0, spacing preserved).
- [x] **`WorkAreaService`/`WorkAreaController`** — `GET /v1/workareas/catalogue`, `GET /v1/workareas/instances`, `POST .../instances` (enable a master at a terminal/shared/off-airport scope, de-duplicates an identical terminal-scoped request), `POST .../instances/{id}/active`, `POST .../instances/{id}/capabilities`, bulk CSV import (`.../import/preview`, `.../import/apply`) with per-row validation and idempotent apply. — ✅ _Completed: 2026-11-18_

## Step 10.2 — Backend: resourcing core ✅ DONE

- [x] **`AircraftVisit`** — get-or-create by `flightLegId`, snapshots registration/scheduled-on-block/terminals, `needsImpactReview` computed on read (see architecture note above), `acknowledge()` re-snapshots without touching allocations. — ✅ _Completed: 2026-11-18_
- [x] **`Resource`/`ResourcePool`** — person/equipment identity and homogeneous pool capacity; `Resource.isQualifiedAt(Instant)` checked at proposal time against the window end. — ✅ _Completed: 2026-11-18_
- [x] **`RequirementTemplate`** — versioned, `demoFixture=true`-flagged example workload inputs (never presented as an official standard); `Requirement` — generated only on an explicit request, never silently regenerated on flight-data drift. — ✅ _Completed: 2026-11-18_
- [x] **`Allocation`** — guarded state machine (`DRAFT→PROPOSED→APPROVED→ACCEPTED→IN_PROGRESS⇄PAUSED→COMPLETED`, plus `CANCELLED`/`NO_SHOW`), `@Version` optimistic lock (this codebase's second use of it, after `flight_leg.version` — deliberate, not blanket), `fulfillsPoolAllocationId` for the pool-replaced-by-named accounting rule. — ✅ _Completed: 2026-11-18_
- [x] **`ActualDeploymentSegment`** — the authoritative record for actual-use KPIs; nullable `actualEnd` (ongoing/provisional), nullable `standAssignmentId` (UNATTRIBUTED when physical presence can't be confirmed against one stand window, e.g. across a tow). — ✅ _Completed: 2026-11-18_
- [x] **`V11__resourcing_core.sql`, `V12__resourcing_allocation.sql`** — migrations with the project's customary prose-comment headers; `V12`'s header documents the EXCLUDE-vs-H2 decision in full. — ✅ _Completed: 2026-11-18_
- [x] **`AllocationService`** — `propose()` (NAMED: lock resource row → check overlap → insert; POOL: lock pool row → check capacity → insert), 8 guarded transition methods, `recordActualSegment()`. Conflicts return the same "typed sentinel, controller maps to 409" shape as `StandAssignmentService` — no new exception-to-HTTP convention needed. — ✅ _Completed: 2026-11-18_
- [x] **`VisitResourceController`/`TerminalResourceController`/`ResourceController`** — full REST surface: visit resource view, requirement generation, allocation propose/transition/actual-segment recording, terminal-level aggregate summary, resource/pool listings. GETs ungated; mutations gated `CONTROLLER/PLANNER/TENANT_ADMIN` (propose/approve/cancel) or additionally `HANDLER` (accept/start/pause/resume/complete/no-show/record-actual), matching `TurnaroundController`'s existing widening pattern. — ✅ _Completed: 2026-11-18_

## Step 10.3/10.4 — KPI computation & concurrency correctness ✅ DONE

- [x] **`AllocationMetricsService`** — pure, no Spring/DB dependency (same shape as `RiskScorer`): `summarizeWorkArea` (required/assigned/actual/coverage/shortfall at an instant, with the pool-fulfilled-by-named accounting rule) and `aggregate` (distinct-person union, per-person interval-union staff-hours, named-equipment-by-type, actual-staffing-completeness). — ✅ _Completed: 2026-11-18_. Test: `AllocationMetricsServiceTest` — 9/9, directly exercising acceptance scenarios 3, 4, 5, 7, 8, 10, and part of 12 (midnight-spanning interval, open/ongoing segment).
- [x] **Concurrency** — `AllocationConcurrencyTest`: two real threads, `CountDownLatch`-synchronized, both calling `AllocationService.propose()` for the same resource/overlapping window on two different visits — exactly one succeeds, the other gets a conflict (scenario 6). `AllocationServiceTest`: pool-capacity rejection at and over capacity (scenario 7), qualification-expiry rejection (scenario 12). `AllocationTest`: the guarded state machine, 8 cases including "cannot cancel a completed allocation" and "completed still counts for reporting but no longer occupies capacity" (the bug described in the architecture notes). — ✅ _Completed: 2026-11-18_

**Defects found and fixed during this work** (same discipline as Phase 5's `IncidentService.getOwned()` finding):
1. `AllocationMetricsService.summarizeWorkArea` used `occupiesCapacity()` (conflict-oriented) instead of a reporting-oriented status set, under-counting `COMPLETED` allocations as "assigned." Fixed by introducing `Allocation.REPORTING_STATUSES`/`countsForReporting()`, kept deliberately separate from `OCCUPYING_STATUSES`/`occupiesCapacity()`.
2. `VisitResourceController`'s aggregate reporting window was derived only from `Requirement` rows, so an ad-hoc `Allocation` proposed with no requirement (a real, supported path) was invisible to `distinctPeopleCount`/`staffHours`/completeness even with real actual-deployment evidence recorded. Found via live curl walkthrough against the running dev stack (not by a unit test), fixed by also folding allocation windows into the min/max window calculation.

## Step 10.5/10.6 — Frontend ✅ DONE

- [x] **`WorkAreaAdministration.tsx`** (`/admin/work-areas`, `canAdmin`-gated) — catalogue table with description-status badges, per-instance enable/disable chips, CSV bulk import with mandatory preview before apply. New UI pattern for this app (no prior admin matrix to extend), kept to the existing card/typography language. — ✅ _Completed: 2026-11-18_
- [x] **`AircraftResourceBoard.tsx`** (`/resources`) — search by flight/registration/route/date/terminal, URL-synced filters (`LiveFlightBoard.tsx` convention). Defaults to today's date and caps rendered rows at 200 with a "narrow your filters" note — found live (this tenant has ~3,400 flights; an unfiltered table froze the snapshot tooling) and fixed before considering this step done. — ✅ _Completed: 2026-11-18_
- [x] **`VisitResourceDetail.tsx`** (`/resources/visits/:flightLegId`) — full page (not a drawer, given content depth): impact-review banner with acknowledge action, stand history, required/assigned/actual table, aggregate KPI strip, requirement generation, allocation propose form, per-allocation action buttons gated by status and role. — ✅ _Completed: 2026-11-18_
- [x] **`RequiredVsAssignedChart.tsx`, `DemandCapacityChart.tsx`, `TerminalResourceDashboard.tsx`** (`/resources/terminal-dashboard`) — Recharts, matching `TrafficByHourChart.tsx`/`PunctualityTrendChart.tsx` conventions exactly (`ResponsiveContainer`, CSS custom-property colors, `NoDataNote` empty states). — ✅ _Completed: 2026-11-18_
- [x] **`auth.tsx`** — `canManageAllocations`/`canOperateAllocations` added as named aliases over the existing role predicates, so call sites read on their own terms. `Sidebar.tsx`/`AppShell.tsx` wired with the four new routes. — ✅ _Completed: 2026-11-18_
- [x] **New backend-exposing surface not in the original plan**: `ResourceController` (`GET /v1/resources`, `GET /v1/resource-pools`) — the original design didn't expose a read endpoint for resources/pools, which the allocation-propose UI needs to populate its dropdowns; added once this gap was discovered while building the frontend. — ✅ _Completed: 2026-11-18_

## Step 10.7 — Tests ✅ DONE

- Backend: 34 new tests across `WorkAreaCatalogueSeederTest` (4), `AllocationMetricsServiceTest` (9), `AllocationTest` (8), `AllocationServiceTest` (3), `AllocationConcurrencyTest` (1), `VisitResourceServiceTest` (7), plus 2 new cases added to `CrossTenantAuthorizationTest`. **Full suite: 180 tests, 0 failures, 0 errors, 1 skipped** (the pre-existing, intentionally-gated `FlightAwareLiveSmokeTest`) — zero regressions to the prior 146.
- Frontend: `AircraftResourceBoard.test.tsx` (3 new tests: renders flights, filters by registration, empty state). **Full suite: 17 tests, 0 failures** — zero regressions to the prior 14. `npm run build` and `npm run lint` both clean.

## Step 10.8 — Live verification against the real dev stack ✅ DONE

Performed against the actual running Compose stack (`infra-postgres-1`/`infra-api-1`/`infra-web-1`), not just tests:

1. **Migrations** — `V10`–`V12` applied cleanly against real Postgres 16 on container start (out-of-order, same as the existing `dev-seed` convention).
2. **Catalogue seed (scenario 1)** — `GET /v1/workareas/catalogue` returns exactly 33 entries; `CLC _ LOADCONTROL`'s spacing preserved; restart re-ran the seeder and inserted 0 new rows.
3. **Terminal/shared instances (scenario 2)** — `WorkforceDemoFixtureSeeder` queried this tenant's **real** `Stand.terminal` values (not invented placeholders) and enabled RAMP at both real terminals found ("1 - Concourse D", "2 - Concourse F, remote") plus one SHARED `CLC _ LOADCONTROL` instance, sharing the same master id — confirmed via `GET /v1/workareas/instances`.
4. **Full allocation lifecycle** — `GET /v1/visits/{flightLegId}/resources` (get-or-create) → `POST .../allocations` (NAMED, against a seeded "Demo Ramp Agent") → `approve` → `accept` → `start` → `POST .../actual-segments` → `complete`, every step returning the expected status over real HTTP against real Postgres.
5. **Concurrency conflict (scenario 6, live)** — a second `propose` for the same resource over an overlapping window returned `HTTP 409` immediately.
6. **Aggregate correctness** — after the fix described above, `GET .../resources` reported `distinctPeopleCount: 1`, `staffHours: 0.38` (23 of the 23.5 recorded minutes — whole-minute truncation, a known, acceptable precision simplification), `actualStaffingCompletenessPercent: 100`.
7. **Browser-rendered**, dev-auth-bypass session, `controller` role: `/resources` (defaults to today, correctly shows "no flights match" since this demo dataset's flights are all historical), `/resources/visits/{id}` (full visit detail rendering real stand history, aggregate KPIs, populated propose-allocation dropdowns, the completed allocation), `/resources/terminal-dashboard` (correct empty states for a terminal/date with no matching visits). **Zero browser console errors or warnings** on every page checked.

**Not verified live** (tracked as open items below, not silently skipped):
- Requirement generation's terminal-match happy path — this tenant's real ingested flights (OpenSky/simulated) carry no terminal data at all (a known, pre-existing limitation, same one Phase 8 documented for OTP verification), so there is no real flight to exercise `generateRequirements`'s terminal-resolution path against live. Covered instead by `VisitResourceServiceTest`'s two dedicated cases (terminal match creates a requirement; no match skips without inventing an instance) against a seeded synthetic flight with a terminal — this is the more reliable verification for an exact-value claim like this one anyway.
- Pool-capacity rejection and qualification-expiry rejection live via curl — covered by `AllocationServiceTest` instead, for the same reason.

## Step 10.9 — Docs ✅ DONE

- [x] `docs/AEROOPS_SOLUTION_INTENT.md` §7d added.
- [x] `docs/AEROOPS_SYSTEM_DESIGN.md` §5d added.
- [x] `docs/enhancements/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md` — the spec copied per its own §12 instruction, §11's delivery checklist filled in with real timestamps/evidence.
- [x] This document.

## Open items (per spec §13 — configuration gaps, not reasons to postpone the code framework)

- Real terminal-to-work-area mappings, confirmed meanings for the ~20 "Confirm meaning"/"Confirm responsibilities" codes, a real staffing-standard source, a real roster/workforce feed, travel-time rules, and attendance-evidence sources all remain unresolved business facts. The code ships with `demoFixture=true`/`descriptionStatus=UNVERIFIED` fixtures so the framework is real and usable without fabricating any of these.
- Heatmap and Gantt chart components (spec §8) not built — see architecture notes above.
- Pooled-equipment-by-type rollup not built (named equipment only) — see architecture notes above.
- No dedicated CRUD UI for creating `Resource`/`ResourcePool` rows yet — today these come from the demo seeder or direct API calls; the allocation-propose UI only *consumes* `GET /v1/resources`/`GET /v1/resource-pools`.
- `WorkAreaCapability` (permitted role/skill/equipment-type validation) has a repository and entity but no enforcement wired into `AllocationService.propose()` yet — an out-of-scope role can currently be proposed against a work area without being rejected for that specific reason (overlap/capacity/qualification checks still apply).

## How to turn this off

No feature flag — like `/live` (Phase 8), this is a plain, always-available set of routes/endpoints reading tenant-scoped data no differently from any other page. To remove it: delete `services/api/src/main/java/com/aeroops/workarea/`, `services/api/src/main/java/com/aeroops/resourcing/`, migrations `V10`–`V12` (and accept the Flyway history that references them, same caveat Phase 8 noted for its own removal instructions), the five new frontend pages/two chart components, and the four new routes/nav entries. `WORKFORCE_DEMO_FIXTURES_ENABLED=false` in `infra/.env` (or unset, since the dev profile default is `true` but the base profile default is `false`) disables only the demo fixture seeding, independent of removing the feature itself.
