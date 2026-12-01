# AeroOps — Solution Intent

**Version:** 1.0  
**Date:** 29 September 2026  
**Status:** Proposed; validate with the pilot airport and operational partners  
**Companion documents:** `AEROOPS_PROJECT_PLAN.md`, `AEROOPS_SYSTEM_DESIGN.md`, `AEROOPS_IMPLEMENTATION_PLAN.md`

## 1. Purpose

AeroOps is an airport operations intelligence and collaboration platform. It brings approved flight, stand and turnaround information into one current view so an Airport Operations Control Centre (AOCC) and its partners can spot problems, coordinate responses and understand what happened. It complements existing airport systems and leaves operational authority with the designated people and systems.

**Product statement:** Give airport teams a trustworthy shared view of each flight and turnaround, explain exceptions early, and help authorized people act before avoidable delays compound.

## 2. Problem and opportunity

Airport operations span the airport operator, airlines, ground handlers and other partners. Their updates often arrive through separate systems and at different times. A controller may need to compare a flight feed, stand board, handler update and telephone call to determine whether a turnaround remains feasible. Missing or conflicting information can hide a stand conflict or late service task until intervention is difficult.

The initial opportunity is a common operational timeline with visible source, timestamp and freshness for every important update; explicit ownership of exceptions; and simple, explainable alerts. AeroOps should reduce time spent assembling the picture and improve coordination. Any measured impact on departure punctuality must be demonstrated in a pilot rather than assumed.

## 3. Intended users and decisions

| User | Decision supported | Typical view or action |
|---|---|---|
| AOCC controller | Which flights need intervention now? | Flight board, at-risk turnaround list, exception ownership |
| Stand planner | Are assignments feasible, and where is a conflict? | Stand occupancy and overlapping-window warning |
| Ground-handler supervisor | Which tasks are late or unassigned? | Team workload and task escalation |
| Ramp agent | What task should I update, and by when? | Focused mobile web task list |
| Airline liaison | What has changed on this flight? | Timeline, source and estimated readiness |
| Operations manager | What patterns need process improvement? | KPIs, audit and post-operation analysis |
| Auditor/security administrator | Who saw or changed a record? | Access controls, action history and data lineage |

## 4. Pilot outcome and boundaries

The first pilot at **one airport** follows a defined set of flights from an inbound update through on-block, stand occupancy, parallel turnaround tasks, readiness and off-block. Staff can report incidents, resolve exceptions and see when a source is stale. A narrow, approved feed and authorized manual updates supply the data. Simulated data remains available for development and rehearsal.

### Included in the MVP

1. Flight list, detail, status and source lineage.
2. Stand occupancy and conflict warnings with human resolution.
3. Configurable turnaround milestones and task ownership.
4. Incident and exception assignment, escalation and audit history.
5. AOCC dashboard and mobile web task updates.
6. Data ingestion, validation, deduplication, replay and freshness monitoring.
7. Role and tenant scoped access, audit records and operational alerts.
8. Explainable, rule-based delay-risk indications; an optional read-only copilot behind a feature flag after security review.

### Outside the MVP

ATC or aircraft control; runway and safety-critical commands; autonomous stand assignment or external-system writeback; passenger-level or baggage-level identity data; comprehensive baggage, security, cargo, maintenance and IoT modules; native mobile apps; predictive ML that acts on its own; and a claim of formal A-CDM compliance. These require separate business cases, interfaces and approvals.

## 5. Operating principles

- **The source of truth stays explicit.** The AODB, resource system or designated partner owns its authoritative fields. AeroOps records the source and never silently overrides a correction.
- **Humans control consequential changes.** Alerts and AI output advise; a person with appropriate authority approves operational actions through the applicable workflow.
- **Uncertainty is visible.** Show planned, estimated and actual times separately. Show the last update and suppress confident recommendations when a feed is stale.
- **Each airport is isolated and configurable.** Airport-specific rules, stands, task templates, sources, roles and retention policies are configuration; cross-tenant access is denied by design and tested.
- **Build one working flow before expanding.** Deliver the complete flight-to-off-block journey with a real operator, then add partners and modules.
- **Keep a manual fallback.** Airport teams must be able to use established procedures during a platform or feed outage.

## 6. Target workflow

```mermaid
flowchart TB
  A["Approved flight update"] --> B["Validate and reconcile"]
  B --> C["Flight and stand view"]
  C --> D["Turnaround tasks and milestones"]
  D --> E["Risk or exception flagged"]
  E --> F["Controller reviews and coordinates"]
  F --> G["Outcome recorded and measured"]
```

An inbound event is authenticated, checked against its contract and mapped to an airport tenant. The system stores the original event and applies it idempotently to a canonical flight. Stand assignments and task updates update the timeline. A rule may flag an overlapping stand window or an overdue task, with the evidence shown to a controller. The controller assigns an owner, coordinates outside or inside AeroOps as permitted, and records the outcome. Later corrections remain traceable.

## 7. Proposed solution shape

A modular backend serves a web AOCC interface and mobile-friendly task screens. Adapters normalize approved partner feeds into versioned events. PostgreSQL stores operational state, event identity and audit records. Identity uses OIDC with role, airport and organization scope. Dashboards read governed application APIs. The optional copilot can call only approved, read-only operational queries under the requesting user's permissions; answers include sources and freshness.

The pilot favors a modular deployable application over early microservice fragmentation. Broker, warehouse and ML infrastructure can be introduced when measured throughput or use cases justify them. Hosting location, tenancy arrangement, identity federation and data retention remain subject to the airport's security and legal review.

## 7a. Implemented web portal (Phase 6)

The AOCC web interface described above (§7) is implemented as a single-page React application (`apps/web`) served behind the same OIDC login and tenant isolation as the API. See `docs/AEROOPS_EXECUTION_PLAN_PHASE6.md` for the engineering detail; this section records what it means at the solution level.

**Routes and modules:** Operations Overview (KPI cards, schematic apron/stand view, operational charts, exceptions panel), Flights (searchable/sortable board and a tabbed flight detail — Summary, Turnaround, Stand, Incidents, Audit), Gates & Stands (occupancy diagram, hour-of-day assignment timeline, assignment history), Aircraft Turnaround (active-turnaround board), Incidents & Exceptions, Analytics & Reports (metrics with their definitions and denominators shown inline, not hidden in a tooltip), AI Operations Copilot (explicit "not available" state — see §4 item 8 and the roadmap's Gate G3), Administration (tenant-admin only), and a Roadmap page listing what is intentionally not built and why.

**Authorization and tenancy:** the portal introduces no second authentication system — it reuses the existing Keycloak OIDC login and the backend's tenant-claim-bound `TenantContext`. Role-gated UI (which buttons and tabs render) mirrors the backend's `@PreAuthorize` matrix but is not itself a security boundary; the API enforces authorization independently of what the UI shows. There is one authorized airport per signed-in user — the header shows that airport's name, never a switcher, because the current tenancy model binds exactly one tenant per JWT.

**Data flow and freshness:** every figure on every page is read from the existing governed APIs (plus five small new read-only endpoints added in Phase 6 for airport info, the full stand list, and assignment/audit history — see the system design document's data-model note). Nothing is computed or fabricated outside those APIs. A persistent "Demo data" banner marks the environment as running on the synthetic feed (`SimulatedFeedScheduler`), consistent with §4's statement that simulated data remains available for development and rehearsal, and distinct from a live pilot feed.

**Known data-model gaps, shown honestly rather than invented:** incident severity and stand compatibility rules are not yet captured anywhere in the data model, so the portal states this directly wherever those fields would otherwise appear, rather than displaying a placeholder value as if it were real. (Aircraft type/registration are now captured — see §7b — but only for flights sourced from the FlightAware adapter; a flight from the simulated feed or OpenSky still shows the honest "not provided by source" state.) The turnaround view's parallel-task layout is a visual interpretation of the existing flat, sequence-ordered task template — the system does not yet store a configured task-dependency graph.

## 7b. Second real-data provider and turnaround pairing (Phase 7)

A second, opt-in, disabled-by-default flight-data provider (FlightAware AeroAPI, `com.aeroops.feed.flightaware`) adds airline name, aircraft registration/type, terminal/gate, and OFF/ON (takeoff/landing) milestones that neither the simulated feed nor the OpenSky adapter (§7a) carry — see `docs/AEROOPS_EXECUTION_PLAN_PHASE7.md` for the engineering detail. **FlightAware's actual API reference is login-gated**, so the field mapping this adapter uses is an explicitly flagged, unverified best-effort hypothesis until a real key is supplied and tested; it is usage-billed (no free tier), unlike OpenSky.

This phase also introduces **turnaround pairing**: a proposed (never automatic) link between an inbound and a later outbound flight of the same aircraft, confirmed, rejected, or unlinked by a human, used to compute a real turnaround duration once both flights' actual block times are known. This is the first mechanism in the system that connects two separate flight legs by aircraft identity rather than treating each leg in isolation — it does not change how any existing turnaround task is created or completed, only adds an optional, human-confirmed link that a task can be created from.

A flight's gate/terminal (reported by FlightAware) and its assigned stand (the pre-existing `Stand`/`StandAssignment` system of record) remain two independent facts with no automatic linkage — a deliberate scope decision for this phase, not an oversight.

## 7c. DXB Live Flight Operations Dashboard (Phase 8)

A new, purpose-built dashboard (`/live` in the web portal) implements this document's punctuality/delay concepts as a precisely-defined, server-computed set of metrics — see `docs/AEROOPS_EXECUTION_PLAN_PHASE8.md` for the exact formulas. Arrival/departure on-time performance (A15/D15: actual block-time delay strictly under 15 minutes), signed delay-minute distributions, hourly traffic, and route/city rankings are computed once, server-side (`com.aeroops.flightops.FlightOpsMetricsService`), from the same governed flight data every other page already reads — not duplicated or re-approximated client-side the way the earlier `/analytics` page's metrics are.

**A real, structural limitation surfaced by building this, not introduced by it:** OpenSky (this environment's only real-world flight-data source, per §7a) carries no scheduled time at all. Since every metric here is defined around a flight's *scheduled* time, the dashboard correctly reports "0 scheduled arrivals" and "Not available" OTP for an environment running only on OpenSky — an accurate reflection of a real data-source gap, not a bug to paper over. This becomes directly actionable the day a scheduled-time-bearing source (e.g. a verified FlightAware connection, or the roadmap's eventual approved partner feed) is connected.

City/country names shown on this dashboard come from a small, static reference table shipped with the application (not a live lookup service) — a code outside that table still appears, labelled "City not available," never a guessed name.

## 7d. Terminal Work Areas & Aircraft Resource Allocation (Phase 10)

A new capability lets an authorized controller answer, for a selected aircraft visit: which work areas supported it, how many people/equipment units were required, assigned and actually deployed, and where shortages or conflicts occurred — see `docs/AEROOPS_EXECUTION_PLAN_PHASE10.md` for the engineering detail and `docs/enhancements/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md` for the full business specification this phase implements.

A 33-code work-area master catalogue (`CHKIN`, `RAMP`, `CLC _ LOADCONTROL`, etc.) is seeded verbatim from the business's own supplied list; **most display labels remain explicitly unverified business vocabulary**, never promoted to "confirmed" by this phase. Each master can be enabled at one or more real terminals, as a shared/centralized instance, or as an off-airport instance — functional configuration kept deliberately separate from the physical airport→terminal→stand hierarchy already modeled by `Stand`/`StandAssignment`, which this phase reuses rather than duplicating.

Resource allocation distinguishes **named** (a specific person/equipment identity) from **pooled** (a homogeneous quantity drawn from shared capacity) commitments, with a guarded workflow (propose→approve→accept→start→complete, plus cancel/no-show) and a server-side-enforced rule that replacing pool units with named people never double-counts total staffing. **Actual deployment** — recorded separately from the workflow status — is the authoritative source for staff-hours and on-duty-count KPIs; missing evidence is reported as incomplete, never fabricated as zero.

**A real concurrency guarantee, not just a best-effort check:** two controllers proposing the same person against two overlapping windows at the same instant — only one can ever succeed, enforced by a database-level row lock taken before the conflict check, not an application-level race that could lose under real load.

**What stays unverified, by design:** real terminal-to-work-area mappings beyond what this tenant's own stand data already shows, confirmed meanings for the catalogue's "Confirm meaning" codes, any real staffing-standard (every requirement template shipped is a clearly labelled example, never "this is how many people a flight actually needs"), a real roster/workforce feed, and attendance-evidence sources. These are configuration gaps for a local owner to close, not reasons the code framework was withheld.

## 8. Outcomes and measures

| Outcome | Pilot measure | Initial target or decision rule |
|---|---|---|
| Timely shared view | Accepted events visible within 30 seconds | At least 95% at agreed pilot load |
| Trustworthy flight record | Sampled fields matched to authoritative source | At least 99% for agreed fields |
| Usable turnaround record | Required milestones completed | Baseline and improvement target agreed with handler |
| Actionable alerts | Controller-confirmed useful alerts | Threshold agreed after first shadow week |
| Reliable service | Availability during agreed pilot hours | At least 99.5% |
| Safe access | Cross-tenant disclosure in tests | Zero |
| Accountable operation | Changes to stands, tasks and incidents audited | 100% of supported mutations |

Targets are proposed acceptance criteria, not claims about current airport performance. Establish definitions and baselines during discovery. Record false alerts, missing events, latency, user adoption and incident response alongside any punctuality measures.

## 9. Delivery intent and gates

The working baseline is a 24-week path: discovery and contracts (weeks 1–4), foundation (5–7), operational core (8–11), approved integration and AOCC interface (12–14), hardening and readiness (15–18), bounded shadow pilot (19–22), and evaluation (23–24). Gates require sponsor and access confirmation, approved data contracts, integrated security testing, fallback rehearsal, and airport operational sign-off. If live access is delayed, development continues on synthetic feeds while the live pilot gate moves.

## 10. Key assumptions and unresolved decisions

- A pilot airport, sponsor, AOCC owner and ground-handler representative will be named.
- Data owners will authorize at least one representative flight/stand or turnaround feed and agree an interface contract.
- The airport will identify the authoritative system for flight and stand fields and define who may correct them.
- Stand compatibility rules, milestone vocabulary, service targets and escalation paths will be supplied by local operations.
- Security, privacy, residency and safety owners will review the specific deployment before live use.
- Budget, cloud provider and commercial model will be decided after the first airport's integration and hosting constraints are known.

## 11. Definition of success

AeroOps is ready for broader rollout when the pilot team can complete a representative operational day with trustworthy flight and turnaround status, clearly assigned exceptions, recoverable and secure service, auditable decisions, and evidence that staff find the shared picture useful. Expansion to additional airports or automated recommendations requires a separate review of the pilot results and local operating rules.
