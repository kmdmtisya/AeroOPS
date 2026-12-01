# AeroOps — System Design Document

**Version:** 1.0 | **Date:** 29 September 2026 | **Status:** Proposed architecture for discovery validation

## 1. Design intent and boundaries

AeroOps consumes permitted operational feeds and operator updates to provide a shared airport view. It does not control aircraft, ATC, runway operations, or safety systems. The authoritative AODB/resource system remains the owner of its records. External writeback requires a later, separately approved design and safety assessment.

Actors: AOCC controller, stand planner, ground-handler supervisor/agent, airline liaison, airport administrator, integration service, auditor. Configure each airport as a tenant with its own locations, time zone, turnaround templates, roles, data sources and retention schedule. Store canonical timestamps in UTC and render locally.

## 2. Context and components

```mermaid
flowchart TB
  S["AODB / handler / approved feeds"] --> I["Adapters + validation"]
  I --> E["Event bus"]
  E --> C["Operational core"]
  C --> D["PostgreSQL + audit"]
  C --> U["AOCC web + mobile web"]
  C --> A["Advisory rules + read-only copilot"]
```

**Deployment recommendation for MVP:** modular Spring Boot backend, React/TypeScript web client, PostgreSQL transactional store, Keycloak OIDC authentication, container deployment and object storage for approved artifacts. Use an event broker such as Kafka only when feed volume, replay and independent consumers justify it; begin with transactional outbox plus a small broker if needed. Avoid splitting into microservices before integration boundaries are stable. Optional Python model service is separate and read-only. Version dependencies during implementation against supported releases and the airport's security baseline.

## 3. Bounded modules

| Module | Owns | Inbound | Outbound |
|---|---|---|---|
| Integration | feed adapters, schema validation, dead-letter/replay | polling, API, files, webhooks | normalized events with lineage |
| Flights | canonical flight instance, planned/actual times, status | scheduled/updated flight events | flight projections |
| Resources | stands/gates, occupancy windows, manual proposals | stand assignment events | conflict warnings; approved updates only in AeroOps |
| Turnaround | templates, tasks, milestone timeline, SLAs | on-block, task updates, off-block | progress and risk events |
| Exceptions | incident record, assignee, status, notes | manual reports and rules | alerts/escalations |
| Insights | KPI aggregates and risk rules | domain events | dashboard, explanations |
| Identity/audit | tenancy, user context, permissions, immutable action history | OIDC claims, app actions | authorization decisions, audit export |
| Copilot (optional) | governed query orchestration | authorized natural-language question | cited answer with freshness and limits |

## 4. Data model

Every operational row carries `tenant_id`, `created_at`, `updated_at`, `source_system`; externally supplied rows also carry `external_id`, source event ID and raw ingestion reference. Key records:

| Entity | Important fields and constraints |
|---|---|
| AirportTenant | id, ICAO/IATA identifiers, timezone, config version |
| FlightLeg | id, tenant_id, carrier, flight number, service date, origin, destination, scheduled/estimated/actual on/off-block, lifecycle, version; unique source identity per tenant |
| Stand | id, tenant_id, stand code, capacity/compatibility metadata, active intervals |
| StandAssignment | flight_id, stand_id, effective interval, status, source, version; detect interval overlap with compatibility policy |
| Turnaround | flight_id, template version, planned/actual boundaries, state |
| Milestone | turnaround_id, type, planned/estimated/actual time, source, confidence, revision, recorded_at |
| Task | turnaround_id, type, owner organization, due time, status, completion time |
| Incident | id, category, severity, flight/stand links, owner, opened/resolved, notes |
| SourceEvent | tenant, source, external event ID, schema version, received/occurred time, payload checksum, status; unique dedupe key |
| AuditEvent | actor, tenant, action, target, before/after reference, timestamp, correlation ID |

Keep raw feed payloads separately with restricted access and retention. PII is excluded from the MVP unless a specific workflow, lawful basis, and access policy require it. Flights can have repeated legs and reassigned stands; record history rather than overwriting provenance.

**Implemented vs. target data model (as of Phase 6):** the *target* model above includes fields the current implementation does not yet capture — `Stand`'s compatibility metadata, `Incident`'s severity, and any aircraft-type field on `FlightLeg` or `Stand`. The web portal (§5a) surfaces these gaps explicitly in its UI rather than defaulting them to a placeholder value. `Task`'s target "owner organization" field is also not yet implemented — tasks are tracked by sequence and completion only, with no stored dependency graph between them (the portal's turnaround view renders a visual grouping around this limitation, not a claim that one exists in the data).

## 5. State and event contracts

Inbound event envelope: `event_id`, `tenant_id`, `source`, `event_type`, `schema_version`, `occurred_at`, `received_at`, `correlation_id`, `payload`. Validate required fields, source authentication, tenant mapping and time semantics. Persist raw input, deduplicate using source/event ID, normalize, update state transactionally, emit an outbox event and acknowledge. Malformed or conflicting input enters a review queue with reason; replay is idempotent.

Typical milestone flow: scheduled → inbound update → on-block → disembark/unload/service tasks → boarding/loading → ready → off-block. Task order is configurable and concurrent, and each milestone distinguishes expected, estimated and actual time. Never infer actual completion solely from forecast. Late or corrected events may revise projections while retaining revision history. Stand conflicts compare time windows and compatibility; controller resolves them in an authorized workflow.

Example endpoints (tenant resolved from authenticated context, never trusted from the request alone): `GET /v1/flights?from=&to=`, `GET /v1/flights/{id}`, `GET /v1/stands/occupancy`, `POST /v1/turnarounds/{id}/tasks/{taskId}/updates`, `POST /v1/incidents`, `GET /v1/events/{id}/lineage`. Mutations use idempotency keys and optimistic version checks. Streaming dashboard changes may use server-sent events or WebSocket with reauthorization.

**Implemented endpoints (as of Phase 6)** — the actual current surface, narrower than the illustrative list above and without a streaming transport (the web client instead uses polling at a user-configurable interval, defaulting to 10s): `GET /v1/airport`, `GET|POST /v1/flights`[`/{id}`[`/risk`|`/turnarounds`|`/stand-assignments`|`/audit`]], `GET /v1/stands`, `GET|POST /v1/stands/board`[`?date=`]|`/stand-assignments`, `GET /v1/stands/{id}/assignments`, `GET|POST /v1/incidents`[`/{id}/assign`|`/resolve`], `GET|POST /v1/turnarounds`[`/{id}`[`/tasks/{taskId}/complete`]], `POST /v1/ingest/events`. Every GET is unrestricted beyond authentication (read access does not vary by role in this implementation); mutating endpoints carry `@PreAuthorize` role checks per `AEROOPS_EXECUTION_PLAN_PHASE4.md` Step 4.2's documented matrix.

## 5a. Web portal (implemented, Phase 6)

`apps/web` is a React 18 + TypeScript + Vite single-page application, styled with Tailwind CSS and Recharts, served by the `web` container's nginx (which also reverse-proxies `/v1/` to the API — see `infra/docker-compose.yml`). It is the one implementation of the "AOCC web" box in §2's component diagram; there is no separate mobile-web client (see §8/§9's open-question list — mobile task updates remain unbuilt).

**Shell:** collapsible sidebar (permanent column at `sm:` and above, off-canvas overlay drawer below it) exposing role-filtered navigation; header with the signed-in user's one authorized airport (name/IATA, no switcher — the tenancy model binds exactly one tenant per JWT), global flight search, an airport-local clock with a persisted UTC-display toggle, a configurable polling interval, a connection-status indicator, and theme (light/dark) control.

**Routes:** `/overview`, `/flights`, `/flights/:id` (tabbed: Summary/Turnaround/Stand/Incidents/Audit), `/stands`, `/turnarounds`, `/incidents`, `/analytics`, `/copilot`, `/admin` (tenant-admin only), `/roadmap`.

**Data flow:** every page reads exclusively from the governed REST API listed in §5's "Implemented endpoints" note, polled at the user's configured interval (default 10s) — there is no WebSocket/SSE transport despite §5's "may use" language; React Query provides request de-duplication and caching. Mutations (incident create/assign/resolve, stand assignment, turnaround task completion) call the existing endpoints unchanged and surface their existing optimistic-concurrency/conflict responses to the user rather than retrying silently. Cached data is held in-memory only (React Query's default cache, not persisted storage) and is implicitly scoped to the signed-in user's single tenant for the lifetime of the page.

**Authorization UX:** the frontend decodes the access token's `realm_access.roles` claim client-side, without signature verification, purely to decide what to render (role-gated nav items, tabs, and mutation controls) — the API's own `@PreAuthorize` checks remain the actual authorization boundary, exactly as documented for the pre-portal frontend.

## 5b. Second real-data provider: FlightAware AeroAPI + turnaround pairing (Phase 7)

A second, parallel, opt-in flight-data provider — `com.aeroops.feed.flightaware`, disabled by default — adds airline name, aircraft registration/type, origin/destination terminal and gate, and OFF (takeoff)/ON (landing) milestones that neither `SimulatedFeedScheduler` nor the OpenSky adapter (§5a's sibling, Phase 6 Step 6.7) carry. See `docs/AEROOPS_EXECUTION_PLAN_PHASE7.md` for full detail, including the standing caveat repeated throughout that package's code: FlightAware's real API reference is login-gated, so the request/response shapes here are an explicitly unverified, best-effort hypothesis until a real key is supplied and `FlightAwareLiveSmokeTest` is run against live traffic.

**Provider abstraction:** a new provider-agnostic `ProviderFlightRecord` sits between each provider's own raw record type and `FlightEventPayload`, so a future third provider needs only its own client + mapper, never touching the domain model or UI.

**Gate/terminal modeling decision:** FlightAware's gate/terminal data is stored as flight-level fields only (`FlightLeg.originGate`/`destinationGate`/`originTerminal`/`destinationTerminal`) with no link to `Stand`/`StandAssignment`. A flight's reported gate and its assigned stand remain two independently-tracked facts.

**Turnaround pairing** is a new domain concept: `TurnaroundPairingService` proposes (never auto-confirms) a link between an inbound and a subsequent outbound flight of the same aircraft registration, at the same airport, within a configurable interval. A human confirms, rejects, or unlinks a proposal via `GET/POST /v1/turnaround-pairings...`; confirming only creates the same `PENDING` task shell the existing manual "Start turnaround" action already creates. Actual turnaround duration is computed only once both flights have a recorded actual on/off-block time — otherwise the API names the specific missing piece rather than returning a blank or fabricated value.

**Field-ownership guard:** `FlightLeg.applyProviderUpdate` skips any field named in a new `locked_fields` column before writing it — the mechanism for a future manual-correction feature to stop a feed from silently overwriting a human correction. No correction UI exists yet; this is infrastructure only.

## 5c. DXB Live Flight Operations Dashboard (Phase 8)

A new route (`/live`), new backend aggregate endpoint (`GET /v1/dashboard/flight-ops`, `com.aeroops.flightops`), and a small static airport reference table (`com.aeroops.airport.reference`, ~130 ICAO codes) — see `docs/AEROOPS_EXECUTION_PLAN_PHASE8.md` for the exact formulas (A15/D15 OTP, signed delay buckets, hourly traffic, route/city rankings, operational exceptions) and known coverage limits.

**Computation location:** every metric is computed server-side in `FlightOpsMetricsService` (a plain class with no Spring/DB dependency, same convention as `com.aeroops.risk.RiskScorer`), unit-tested against the exact boundary conditions a punctuality metric needs (the 15-minute threshold, zero-denominator, cancelled/diverted exclusion, midnight cohort assignment) — not computed client-side the way the pre-existing `/analytics` page's metrics are.

**No new live-data transport:** the dashboard polls `GET /v1/dashboard/flight-ops` at the same configurable interval every other page uses; that endpoint reads only already-ingested `flight_leg` rows from Postgres, never calling OpenSky/FlightAware per viewer request — "every viewer shares the same synchronized data" is satisfied by this shared, cheap aggregate, not a new SSE/WebSocket mechanism (none exists anywhere in this codebase).

**Frontend additions:** `TrafficByHourChart`/`DelayDistributionChart`/`RouteInsightsChart` (Recharts `BarChart`, same pattern as existing charts) and `PunctualityTrendChart` — this project's first Recharts `LineChart`, rendering a missing OTP value as a genuine gap (`connectNulls={false}`) rather than a fabricated zero. A new `FlightDetailDrawer` (read-only slide-over) is distinct from the existing tabbed `/flights/:id` page — it never performs a mutation, linking out to the full page for that instead. `theme.tsx` gained a persisted, live-tracking `"system"` mode (previously only read once at initial load) to satisfy this phase's "dark, light and system themes" requirement.

## 5d. Terminal Work Areas & Aircraft Resource Allocation (Phase 10)

Two new packages — `com.aeroops.workarea` (master catalogue, terminal/shared/off-airport instances, capabilities) and `com.aeroops.resourcing` (visits, resources, pools, requirement templates, requirements, allocations, actual deployment) — see `docs/AEROOPS_EXECUTION_PLAN_PHASE10.md` for the full writeup, including two defects found and fixed during implementation.

**Data model, by deliberate reuse rather than duplication:** `AircraftVisit` is a new, thin entity anchoring the feature to a `flightLegId` (get-or-create, never pre-seeded) with an optional `pairingId` into the existing `TurnaroundPairing`. There is no new stand-segment or terminal-assignment entity — stand history is read from the existing multi-row `StandAssignment` (towing already works there), and terminal/gate data is read directly from `FlightLeg` (Phase 7). "Impact review" (a flight's registration/times/terminal drifting after allocations were made) is computed by comparing `AircraftVisit`'s own snapshot fields against the live `FlightLeg` on every read — not an `IngestionService` hook, so this feature carries zero risk to the existing feed pipeline, and never auto-relocates an existing allocation.

**Concurrency:** `Allocation`/`ActualDeploymentSegment` carry `@Version` (this codebase's second use of optimistic locking, after `flight_leg.version` — applied deliberately where a specific risk exists, not as a blanket rule). The real guarantee against two concurrent proposals double-booking the same resource comes from `ResourceRepository.lockForUpdate`/`ResourcePoolRepository.lockForUpdate` (`SELECT ... FOR UPDATE`), taken inside the same transaction as the overlap/capacity check and the insert. **This replaced an initially-planned Postgres `EXCLUDE USING gist` constraint**: this project's test suite runs against H2 in PostgreSQL-compatibility mode (`application-test.yml`), which doesn't support `btree_gist`/`EXCLUDE`, and there is no Testcontainers setup to test against real Postgres instead — the row-lock approach is portable across both and is proven correct by `AllocationConcurrencyTest` using two genuine threads.

**Reporting:** `AllocationMetricsService` is a pure, no-Spring-dependency class (same shape as `com.aeroops.risk.RiskScorer`) implementing the counting rules — required/assigned/actual/coverage/shortfall per work area at an instant, plus visit/terminal-level aggregates (distinct-person union, per-person interval-union staff-hours, actual-staffing completeness). It deliberately uses a *different* status set (`Allocation.REPORTING_STATUSES`, includes `COMPLETED`) than the one used for conflict/capacity checks (`OCCUPYING_STATUSES`, excludes `COMPLETED`) — the first implementation conflated the two and under-counted completed allocations as "assigned," caught by `AllocationMetricsServiceTest`.

**API surface:** `com.aeroops.workarea.WorkAreaController` (catalogue/instance/capability CRUD-ish management, CSV bulk import with a mandatory preview step), `com.aeroops.resourcing.VisitResourceController` (visit resource view, requirement generation, allocation propose/transition/actual-segment recording — mutations gated `CONTROLLER/PLANNER/TENANT_ADMIN`, widened to include `HANDLER` for execution-type transitions, same pattern `TurnaroundController` already uses), `TerminalResourceController` (batch-loaded terminal/date aggregate, same "load once, group in memory" convention as `RiskController.riskBatch()`), and `ResourceController` (read-only resource/pool listings — added once the frontend's allocation-propose form was found to need them, not in the original design).

**Frontend:** `WorkAreaAdministration.tsx` is this app's first admin matrix/grid-editable page (no prior pattern to extend). `AircraftResourceBoard.tsx`/`VisitResourceDetail.tsx` follow the existing search-page→full-detail-page pattern (`FlightBoard.tsx`→`FlightDetail.tsx`), not the drawer pattern, given the content depth. `RequiredVsAssignedChart.tsx`/`DemandCapacityChart.tsx` follow the existing Recharts conventions exactly. A hand-rolled heatmap and allocation-Gantt chart (spec §8) were deprioritized in favor of a tested, working core — tracked as an open item in the Phase 10 doc, not silently dropped.

## 6. Security and tenancy

OIDC login with MFA policy, short sessions and service credentials for integrations. Roles include viewer, handler, controller, planner, tenant admin and auditor; combine role with airport, organization and resource scope. Enforce authorization in API and repository layer, including tenant constraints; test cross-tenant reads and writes. Encrypt transport and storage, rotate secrets, redact logs, audit elevated actions, and segregate integration credentials per tenant. Validate airport deployment residency and legal requirements with the airport's security/privacy teams before selecting cloud region.

AI uses a fixed catalog of read-only tools/metrics and operates under the caller's authorization. Return sources, timestamps and uncertainty; reject unsupported questions and prompt instructions embedded in source data. No generated SQL against production, no action execution, and a per-tenant disable switch. Predictions are visibly advisory, evaluated against held-out periods, monitored for drift and retrained only after review.

## 7. Nonfunctional design and recovery

Pilot targets: 99.5% availability during agreed hours; p95 dashboard query <2 seconds at pilot load; 95% accepted events visible <30 seconds; RPO ≤15 minutes and RTO ≤4 hours as proposed objectives. Size test data, concurrency and throughput during discovery. Monitor ingest lag, event rejection, source freshness, queue depth, API latency, error rates, DB saturation, audit throughput and alert delivery. Use structured logs and traces with correlation IDs. Backups, restore tests, migration rollback plan and an offline/manual operating fallback are prerequisites to live pilot. If source freshness exceeds threshold, show stale-data banners and suppress confident recommendations.

## 8. Integrations, A-CDM and safety

Map source-specific fields to a canonical event model; keep an adapter contract and test fixtures for each source. Data ownership, API rate limits, incident contacts and change notifications belong in a partner agreement. EUROCONTROL's A-CDM specification describes milestones and information sharing including TOBT/TSAT; AeroOps may display such fields only where provided and licensed, and must not claim airport A-CDM compliance without local process and authority validation. A-CDM deployment and safety assessment are separate workstreams.

## 9. Architecture decisions and open questions

Decisions: modular monolith for pilot; external systems remain authoritative; no autonomous operational writeback; tenant isolation at every layer; rule-based risk before ML; copilot is optional. Open questions: first airport and hosting restrictions; approved AODB and handler interfaces; system of record for stand changes; fleet/stand compatibility rules; milestone definitions and SLAs; identity federation; retention policy; operator language and accessibility; service-level agreements; airport safety approval.

## 10. Primary references

- EUROCONTROL, [A-CDM specification](https://www.eurocontrol.int/publication/eurocontrol-specification-airport-collaborative-decision-making-cdm) and [implementation manual](https://www.eurocontrol.int/publication/airport-collaborative-decision-making-cdm-implementation-manual).
- [Spring Boot reference](https://docs.spring.io/spring-boot/reference/) for application and observability capabilities.
- [Keycloak documentation](https://www.keycloak.org/documentation) for OIDC and authorization capability.

These sources inform the proposal; they do not establish approval or compliance for any particular airport.
