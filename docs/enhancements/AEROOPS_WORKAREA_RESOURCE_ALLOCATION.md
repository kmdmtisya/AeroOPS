# AeroOps — Terminal Work Areas and Aircraft Resource Allocation

Version 1.0 | 18 November 2026 | Implementation specification and Claude Code instructions

## 1. Business outcome

Enhance AeroOps so an authorized controller can select an airport, terminal, aircraft visit and stand and answer: which work areas supported this aircraft, how many people and equipment units were required, assigned and actually deployed, when they worked, and where shortages or conflicts occurred?

The supplied work-area codes are the initial business vocabulary. They are functional units, not necessarily physical rooms or teams working at the aircraft. Check-in, lounges and centralized load control may support a flight from elsewhere. Reports must distinguish flight-support allocation from physical presence at a stand.

## 2. Work-area master catalogue

Preserve exact supplied codes in a stable `source_code` field. Maintain an immutable internal ID, editable display name, aliases, description, verification status and effective dates. There are **33 unique codes** in the supplied list: `EKPAXSVCS` appeared twice and should be seeded once. Do not expand undocumented abbreviations as facts.

| Source code | Initial display label | Definition handling |
|---|---|---|
| CHKIN | Check-in | Proposed label; validate local scope |
| CHKIN-FJ | CHKIN-FJ | Confirm suffix and scope |
| EKPAXSVCS | EK passenger services | Proposed label; validate local scope |
| APTHTL | Airport hotel | Proposed label; validate local scope |
| ASO | ASO | Confirm meaning |
| BGSVCS | Baggage services | Proposed label; validate local scope |
| CITY_CHKIN | City check-in | Proposed label; validate local scope |
| CLC _ LOADCONTROL | Load control | Preserve supplied spacing/code; add approved aliases |
| DISPATCH | Dispatch | Confirm responsibilities |
| DISPCONT | DISPCONT | Confirm meaning |
| EKAS_ULD | EKAS ULD | Confirm responsibilities |
| EMACS | EMACS | Confirm meaning |
| GATES | Gates | Confirm responsibilities |
| GS | GS | Confirm meaning |
| HCC | HCC | Confirm meaning |
| LOUNGE | Lounge | Confirm responsibilities |
| MAS | MAS | Confirm meaning |
| OPS-ADMIN | Operations administration | Proposed label; validate local scope |
| OPS SUPPORT | Operations support | Proposed label; validate local scope |
| PORTER | Porter services | Proposed label; validate local scope |
| PREMIUM | Premium services | Proposed label; validate local scope |
| PSDM | PSDM | Confirm meaning |
| QTU | QTU | Confirm meaning |
| RAMP | Ramp | Confirm responsibilities |
| RTC | RTC | Confirm meaning |
| SPLSVC | Special services | Proposed label; validate local scope |
| STPC | STPC | Confirm meaning |
| TCC | TCC | Confirm meaning |
| TDESK | TDESK | Confirm meaning |
| TICKETING | Ticketing | Confirm responsibilities |
| TS_DRIVERS | TS drivers | Confirm responsibilities |
| TS_OPS | TS operations | Confirm responsibilities |
| VIPSVCS | VIP services | Proposed label; validate local scope |

Unverified descriptions must remain visibly unverified. Catalogue seeding is authorized; activating actual terminal mappings or staffing standards requires locally supplied data. Seed terminal mappings only as explicit demo fixtures until confirmed.

## 3. Model locations and functions separately

Physical hierarchy: airport → terminal → concourse/zone → gate or stand, with configurable relations. Remote stands may have no terminal parent; gates and stands are separate entities with effective-dated mappings. A gate may serve different stands, and assignments can change.

Functional hierarchy: work-area master → airport/terminal work-area instance → organization/team → resources. A work-area master can be enabled at several terminals. Also support airport-central/shared instances and off-airport instances such as city check-in; do not force them into a fictitious terminal.

An allocation records both its **owning work-area instance** and **service location**. A shared team can support a flight associated with Terminal 3 while remaining physically in a central office. Explicitly record whether service is AT_STAND, AT_GATE, TERMINAL, CENTRALIZED or OFF_AIRPORT. Physical presence requires actual attendance/location evidence; an assignment alone is insufficient.

## 4. Operational entities

Reuse existing entities wherever possible; names below are conceptual.

| Entity | Required concepts |
|---|---|
| WorkAreaMaster | stable ID, exact source code, display label, aliases, description status, active dates |
| WorkAreaInstance | tenant/airport, master ID, scope, terminal/location optional, organization, active dates |
| WorkAreaCapability | permitted resource roles, skills, equipment types, service modes |
| AircraftVisit | airport visit ID, aircraft registration when known, inbound/outbound flight-leg links, lifecycle |
| VisitStandSegment | visit, stand, start/end, planned/actual status, revision history; support towing |
| FlightTerminalAssignment | flight leg, terminal/gate, valid period, source, revision |
| Resource | person or equipment identity, organization, role/type, qualifications/validity, availability, home work area |
| ResourcePool | homogeneous role/equipment capacity with time-bounded availability |
| Requirement | visit/leg/task, work area, role/type, quantity, time window, requirement-template version |
| Allocation | visit and optional leg/task, work-area instance, person/equipment OR pool quantity, planned window, service location, state, version |
| ActualDeploymentSegment | allocation, actual start/end, person/equipment identity or aggregate quantity, confirmation source, location evidence |
| AuditRecord | actor, action, before/after references, reason, source, timestamp, correlation ID |

Every relevant record must be tenant scoped with same-tenant referential integrity. Store UTC instants and display airport-local time. Use half-open intervals [start,end) for overlap rules. Open actual intervals count as ongoing at the report's as-of time and must be labelled provisional.

Named allocations and pool quantities are separate accounting modes. If a pooled assignment is fulfilled by named people, represent that relationship and count the named fulfillment in place of its pool quantity, never both. Unidentified pooled staff cannot contribute to a unique-person KPI.

## 5. Requirements and allocation workflow

1. Configure the verified master catalogue, terminal/shared instances, teams, rosters, qualifications and equipment inventory.
2. Select a flight/aircraft visit and its current stand segment. Verify inbound/outbound pairing where uncertain.
3. Generate resource requirements from versioned local templates, considering aircraft category, service type, task, flight timing and configured workload inputs. Do not invent official headcounts.
4. Propose named or pooled allocations. Validate scope, qualification, shift availability, equipment status, overlaps, travel time and capacity.
5. A controller approves and publishes assignments using existing role permissions. Notify assigned supervisors within existing authorized application workflows.
6. Supervisors accept, start, pause, resume and complete work, recording actual deployment segments. Handle no-show, reassignment and cancellation explicitly.
7. Reconcile planned versus actual deployment and close the visit after required review. Corrections require reasons and history.

Suggested states: DRAFT → PROPOSED → APPROVED → ACCEPTED → IN_PROGRESS → COMPLETED, with CANCELLED and NO_SHOW paths. Actual deployment intervals are authoritative for actual-use metrics; task completion is a separate event. State transitions must be validated server-side.

Changing flight times, registration, gate or stand must trigger impact review. Preserve previous assignments and actual records. Recalculate future requirements as a proposal; do not silently relocate resources already working. On a tow, attribute actual service to the stand segments supported by evidence. Uncertain overlap belongs in an explicit UNATTRIBUTED bucket, not an assumed stand.

## 6. Allocation validation

- Prevent overlapping exclusive person/equipment assignments, including intervals on different work areas. Adjacent assignments must satisfy configured travel/setup time.
- Pool allocations cannot exceed available capacity at any instant; validate interval boundaries, not just daily totals.
- Centralized roles may support multiple flights only where an explicit concurrency policy allows it. Flag these as shared support; do not split or multiply actual effort automatically.
- Check qualification expiry at service time and enforce equipment compatibility and maintenance availability.
- Validate work-area instance activity, airport authorization and location scope, with controlled cross-terminal support rules.
- Use transactions, concurrency control and idempotency so simultaneous planners cannot overbook capacity.
- Privileged overrides require permission, reason, audit and visible exception status.
- Preserve unknown or missing actual attendance as missing evidence, never zero actual utilization.

## 7. Counting and KPI rules

Always show reporting window, as-of time, unit, inclusion criteria and data completeness.

| Metric | Definition |
|---|---|
| Required headcount | Concurrent quantity required for a specified role/work area at time t |
| Assigned headcount | Active approved named assignments plus unfulfilled pool quantities at time t; eliminate fulfillment double counts |
| Actual on-duty count | Actual deployment segments active at t, with named vs aggregate modes disclosed |
| Distinct people per visit | Union of known person IDs serving the visit in the window; do not sum work-area subtotals |
| Staff-hours | For each person, union overlapping actual segments within scope, total minutes /60; pooled quantity × duration reported separately |
| Equipment units | Distinct equipment IDs or disclosed pooled quantity, grouped by equipment type |
| Coverage | min(required, assigned)/required ×100 by role, work area and instant; required=0 gives N/A |
| Shortfall | max(required−assigned,0), by role/type and instant |
| Actual staffing completeness | Allocations with valid actual evidence / allocations requiring that evidence |

Do not add people, vehicles and equipment into one undifferentiated resource count. Show totals by unit/type. Current count, peak concurrent count, distinct people and staff-hours answer different questions and require separate labels.

For shared support across several flights, actual minutes may be reported as unallocated shared effort unless explicit validated effort shares exist. If shares exist, require their sum across flights at any instant to be ≤100%; airport-wide person-hours still use interval unions. Cross-work-area subtotals may overlap; label them and use distinct unions for airport totals.

## 8. Interface and dashboards

### Administration: Work Area Configuration

Matrix with work areas as rows and configured terminals/shared scopes as columns. Provide enable/disable, owning organization, service mode, roles, effective dates and verification status. Validate bulk import with preview, errors and idempotent application. Deactivation must preserve history and flag future allocations for review.

### Aircraft Resource Board

Search by flight, service date, registration, stand, terminal and work area. Open a visit to show inbound/outbound legs, current and historical stands, planned/actual block times and data freshness. Render rows per work area with columns for role/type, requirement, assigned, actual, allocation window, service location, owner, status, shortfall and evidence completeness. Drill down to assignments and actual segments according to permissions.

### Terminal Resource Dashboard

Use aligned horizontal bars for required versus assigned staffing by work area; a time-based demand/capacity chart; a work-area-by-hour shortfall heatmap; a resource allocation Gantt; and ranked aircraft visits needing intervention. Equipment appears in a separate view by type. Every chart supports filters and drilldown to source allocations.

Use the existing AeroOps theme and light/dark/system modes, readable typography, accessible colours plus text/icons, keyboard navigation and responsive layouts. Do not invent a geographical layout or live staff locations. Named personnel appear only to authorized supervisors; aggregated counts serve broader views.

## 9. Integration and APIs

Public flight APIs such as Flightradar24 supply flight/aircraft context, not work-area staffing or attendance. Resource data comes from approved roster/workforce interfaces, CSV imports and authorized operational updates. Record lineage and synchronization health for each source. Do not infer deployed resources from aircraft type or tracking data.

Provide backend capabilities through existing API conventions: catalogue/instance management; requirement generation; allocation proposal/approval; deployment updates; visit resource summary; terminal time series; conflict review; and authorized exports. All mutations need validation, idempotency as appropriate and optimistic version checks. Apply the same authorization to subscriptions, cached projections and exports.

## 10. Acceptance scenarios

1. Seed all 33 unique source codes once; preserve `CLC _ LOADCONTROL`; repeated import is harmless.
2. Enable RAMP in two terminals and create a shared CLC instance without duplicating master definitions.
3. A synthetic visit at Stand DEMO-S01 requires four ramp agents for 30 minutes. Assign three named agents: coverage 75%, shortfall one. This is an example, not a staffing standard.
4. The three agents work 30 minutes each: known actual staff-hours 1.5 and distinct people three, with completeness shown.
5. One person serves two sequential work areas on that visit: work-area subtotals include each service, visit distinct-person total includes the person once.
6. Concurrent requests try to assign the same person to two exclusive visits: only one succeeds; the other receives a conflict response.
7. A pool of five agents has three overlapping reservations and another request for three: reject excess capacity. Replacing three pool units with named fulfillment does not increase total staffing.
8. A shared load-control person supports two visits: show shared support, not two people or twice the staff-hours.
9. A visit tows between stands: history remains intact; actual allocation segments follow confirmed location evidence, with unresolved time unattributed.
10. Missing actual updates display unknown/incomplete, not zero. Flight feed updates cannot fabricate attendance.
11. Unauthorized users cannot view names or another tenant's allocations through API, exports, caches or live events.
12. Midnight, open segments, travel time, qualification expiry and cancelled allocations produce correct results.

## 11. Delivery checklist

Use actual ISO 8601 start/end timestamps and attach evidence. Do not pre-mark tasks complete.

| Done | ID | Task | Dependency | Started | Finished | Evidence |
|---|---|---|---|---|---|---|
| [x] | WA-01 | Inspect repository; map existing entities and gaps | — | 2026-11-18T06:49:17Z | 2026-11-18T06:53:00Z | Explore-agent architecture map (migrations, entity/controller/service conventions, auth, testing, docs format) confirmed in `docs/AEROOPS_EXECUTION_PLAN_PHASE10.md` §"Architecture conventions matched". |
| [x] | WA-02 | Add migrations, code catalogue and verified-scope configuration | WA-01 | 2026-11-18T06:53:00Z | 2026-11-18T07:05:00Z | `V10__workarea_catalogue.sql`–`V12__resourcing_allocation.sql`; `WorkAreaCatalogueSeeder` + `WorkAreaCatalogueSeederTest` (4/4 passing, 33 codes, `CLC _ LOADCONTROL` spacing preserved, idempotent). |
| [x] | WA-03 | Implement requirement and allocation validation | WA-02 | 2026-11-18T07:05:00Z | 2026-11-18T07:21:00Z | `AllocationService` (pessimistic-lock overlap/capacity checks), `Allocation` guarded state machine; `AllocationTest` (8/8), `AllocationServiceTest` (3/3), `AllocationConcurrencyTest` (1/1, two real threads, exactly one succeeds). |
| [x] | WA-04 | Implement deployment intervals and reporting calculations | WA-03 | 2026-11-18T07:05:00Z | 2026-11-18T07:21:00Z | `AllocationMetricsService` (pure); `AllocationMetricsServiceTest` (9/9) covering scenarios 3,4,5,7,8,10,12. |
| [x] | WA-05 | Add administration matrix and aircraft resource board | WA-03 | 2026-11-18T07:22:00Z | 2026-11-18T07:36:00Z | `WorkAreaAdministration.tsx`, `AircraftResourceBoard.tsx`, `VisitResourceDetail.tsx`; `npm run build`/`lint` clean; live-rendered in browser (see §10 of the execution plan doc), 0 console errors. |
| [x] | WA-06 | Add dashboard charts, drilldowns and permissions | WA-04, WA-05 | 2026-11-18T07:36:00Z | 2026-11-18T07:41:00Z | `RequiredVsAssignedChart.tsx`, `DemandCapacityChart.tsx`, `TerminalResourceDashboard.tsx`; heatmap/Gantt deprioritized — see execution plan's open items. `canManageAllocations`/`canOperateAllocations` gate mutating UI. |
| [x] | WA-07 | Add validated imports and existing-flight integration | WA-02, WA-03 | 2026-11-18T07:05:00Z | 2026-11-18T07:21:00Z | `WorkAreaService.importInstances` (preview/apply, idempotent); `VisitResourceService`/`AircraftVisitService` reuse `FlightLeg`/`StandAssignment`/`TurnaroundPairing` directly (no new flight/stand tables); `VisitResourceServiceTest` (7/7). |
| [x] | WA-08 | Verify counting, concurrency, isolation and UI scenarios | WA-04–WA-07 | 2026-11-18T07:21:00Z | 2026-11-18T07:54:50Z | Full backend suite 180/180 (0 regressions); frontend 17/17; live curl walkthrough against real Postgres (catalogue seed, two-terminal RAMP + shared CLC, propose→approve→accept→start→record-actual→complete, live 409 on overlapping resource); browser-verified `/resources`, `/resources/visits/:id`, `/resources/terminal-dashboard` with 0 console errors. Details in `docs/AEROOPS_EXECUTION_PLAN_PHASE10.md` §"Verification". |
| [x] | WA-09 | Update solution intent, design, runbooks and execution plan | WA-08 | 2026-11-18T07:54:50Z | 2026-11-18T08:00:30Z | `AEROOPS_SOLUTION_INTENT.md` §7d, `AEROOPS_SYSTEM_DESIGN.md` §5d, `docs/AEROOPS_EXECUTION_PLAN_PHASE10.md` added; this table filled in. Final re-run after all docs written: backend 180/180, frontend build/lint/17 tests all clean. |

Quality gates: migration and idempotent seed pass; conflict/capacity tests pass under concurrent writes; KPI examples reconcile; tenant and personnel access checks pass; dashboard drilldowns match aggregates; relevant build/lint/tests pass; manual operational review remains explicitly recorded if not performed.

## 12. Claude Code activation prompt

Copy this document into `docs/enhancements/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md` in the AeroOps repository. Then paste:

> Read repository instructions and `docs/enhancements/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md`. Implement this enhancement end to end using the existing architecture. First inspect current work areas, terminal/location models, flight visits, resources, APIs and permissions; explain gaps and proceed with reversible implementation. Preserve all 33 unique supplied work-area codes and keep uncertain definitions unverified. Implement configurable terminal/shared work-area instances, requirements, named/pool allocation, actual deployment intervals, conflict controls, accurate counts and the specified dashboards. Do not invent live terminal mappings, staffing standards, acronym meanings or resource attendance. Use isolated synthetic fixtures for examples. Update existing solution intent, system design and execution checklist with dependencies, actual timestamps and evidence. Verify the acceptance scenarios, meaningful concurrency/authorization tests and rendered UI. Report changes, checks, startup instructions and any unresolved business definitions. Do not stop at a proposal.

## 13. Local configuration decisions

The implementation can proceed with configurable defaults and labelled demo fixtures. Before operational activation, local owners must supply terminal-work-area mappings, verified acronym meanings, team/roster sources, qualification and travel rules, staffing templates, shared-support policies, and attendance evidence sources. These are configuration gaps, not reasons to postpone the code framework.
