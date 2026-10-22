# AeroOps — Execution Plan (Phase 9: Flightradar24 live aircraft radar)

**Version:** 1.0 | **Date:** 22 October 2026
**Purpose:** Translate the request to "configure the application to use the Flightradar24 API for live data streaming" into concrete engineering tasks, following `AEROOPS_EXECUTION_PLAN_PHASE6.md`/`_PHASE7.md`/`_PHASE8.md`'s documentation discipline.

**Where we are:** Phases 6–8 are complete. Every existing flight-data provider (`SimulatedFeedScheduler`, `com.aeroops.feed.opensky`, `com.aeroops.feed.flightaware`) enriches `flight_leg` rows — airline, times, gates, turnaround pairing. Flightradar24 is a fundamentally different kind of data: **live aircraft positions** (lat/lon/altitude/speed/heading), not flight-record fields. There is no position/track model anywhere in this schema. Rather than force position data into `flight_leg`, this phase adds a new, independent, read-only surface: a live radar/map view, with no persistence and no relationship to the existing ingestion pipeline.

## What this integration can and cannot show — read before relying on it

- **The supplied API token is confirmed to be a Sandbox-tier key, not a live-data plan.** Verified empirically on 2026-10-22: three different `bounds` query values — including a tiny box over empty ocean with zero real air traffic — all returned the exact same two/one fixed example aircraft. Sandbox tokens return static example data regardless of query parameters; this is documented Flightradar24 behavior, not a bug in this integration. **The radar page will show the same 1–2 fixed example aircraft, never real DXB traffic, until the token is upgraded to a paid live-data plan.**
- **The JSON response shape IS confirmed against a real response** (unlike FlightAware in Phase 7, which had no key at all) — `Flightradar24PositionRecord`'s field names (`fr24_id`, `flight`, `callsign`, `lat`, `lon`, `track`, `alt`, `gspeed`, `vspeed`, `squawk`, `timestamp`, `source`, `hex`, `type`, `reg`, `painted_as`, `operating_as`, `orig_iata`, `orig_icao`, `dest_iata`, `dest_icao`, `eta`) are real, taken from `GET /api/live/flight-positions/full`'s actual response. What is **not** verified: whether `bounds` (or any other filter) actually scopes results on a paid plan — Sandbox ignores every filter, so this can't be confirmed yet.
- **No persistence, no tenant scoping, no relationship to `flight_leg`.** This is a stateless, on-demand proxy. Nothing here writes to the database, pairs with a flight, or appears on the Flight Board/Flight Detail pages.
- **No live push/SSE** — same convention as the rest of this app (Phase 8). The frontend polls `GET /v1/live-positions` on the existing configurable interval; the backend holds a short in-memory cache (`aeroops.flightradar24.cache-ttl-ms`, default 10s) so N connected browsers don't multiply real, paid API calls.
- **The radar plot is a hand-rolled SVG scatter (equirectangular projection within the configured bounding box), not a tile-based map.** Deliberate: avoids a new npm dependency (Leaflet/Mapbox) and an external map-tile network call for what is fundamentally one small, fixed geographic box — same "custom SVG where a library doesn't fit" convention `StandDiagram.tsx` already established. No basemap imagery, no street/coastline detail — just a bounded grid with aircraft plotted by lat/lon.
- **Aircraft heading rotation is a visual approximation.** The lucide `Plane` glyph's own artwork points roughly north-by-northeast by default; rotating it by the reported `track` degrees is not a navigation-grade heading indicator.

## Progress checklist

- [x] Step 9.1 — Live API verification against the supplied token (confirmed Sandbox tier, confirmed real response shape)
- [x] Step 9.2 — Backend: `com.aeroops.radar` package (properties, client, mapper, controller)
- [x] Step 9.3 — Frontend: `/radar` page, hand-rolled SVG radar plot, nav entry
- [x] Step 9.4 — Config, env vars, Docker wiring
- [x] Step 9.5 — Tests (backend unit, frontend component)
- [ ] **Step 9.6 — Live verification against real traffic — BLOCKED on upgrading the token to a paid live-data plan**

---

## Phase 9

### Step 9.1 — Live API verification ✅ DONE

- [x] Confirmed base URL `https://fr24api.flightradar24.com/api`, auth header shape (`Authorization: Bearer <token>`, `Accept-Version: v1`) by direct `curl` against the real API with the supplied token. — ✅ _Completed: 2026-10-22_
- [x] Confirmed the token is Sandbox-tier: `bounds=25.35,25.15,55.25,55.45` (around OMDB/DXB), a wide Gulf-region box, a swapped-order box, and a 1°×1° box over empty ocean all returned the identical fixed example aircraft set. Response headers show no plan/tier field to detect this programmatically — it was inferred from behavior, not a field. — ✅ _Completed: 2026-10-22_
- [x] Confirmed real field names from `/api/live/flight-positions/light` and `/api/live/flight-positions/full` responses (the latter is richer — airline, aircraft type/registration, origin/destination, ETA — and is what this phase uses). — ✅ _Completed: 2026-10-22_

### Step 9.2 — Backend: `com.aeroops.radar` package ✅ DONE

- [x] **`Flightradar24Properties`** (`aeroops.flightradar24.{enabled,api-token,bounds,cache-ttl-ms}`, disabled/credential-less by default, same `hasCredentials()` convention as every other feed's properties bean). — ✅ _Completed: 2026-10-22_
- [x] **`Flightradar24PositionRecord`/`Flightradar24LiveResponse`** — Jackson records matching the confirmed real response shape, `@JsonIgnoreProperties(ignoreUnknown = true)`. — ✅ _Completed: 2026-10-22_
- [x] **`Flightradar24Client`/`Flightradar24ClientImpl`** — Spring `RestClient`, 5s connect/read timeout, never throws (any failure logged and treated as an empty result, same convention as `OpenSkyFlightClientImpl`/`FlightAwareClientImpl`). — ✅ _Completed: 2026-10-22_
- [x] **`Flightradar24PositionMapper`** — pure static `map(record) -> Optional<LivePositionView>`, skipped only when lat/lon is missing; a malformed/blank timestamp or ETA maps to `null` rather than skipping the whole record. — ✅ _Completed: 2026-10-22_
- [x] **`LivePositionsController`** — `GET /v1/live-positions`, no persistence, no `@PreAuthorize` (read-only, matches every other GET); holds a short in-memory cache keyed by nothing but time (one shared box/feed per environment) so repeated polls within `cache-ttl-ms` don't re-call the upstream API. — ✅ _Completed: 2026-10-22_
- [x] **Tests** — `Flightradar24PositionMapperTest` (7 cases: full record, operating_as/painted_as fallback, missing lat, missing lon, blank timestamp/eta, malformed timestamp) and `LivePositionsControllerTest` (plain unit test with a mocked `Flightradar24Client` — no Spring context needed: disabled-is-unavailable, no-credentials-is-unavailable, successful mapping, unmappable-record-is-skipped-not-thrown, second call within the cache TTL is served from cache and does not re-call the client). — ✅ _Completed: 2026-10-22_
- [x] **Run it** — Dockerized `mvn -B test`: all existing tests plus the new ones pass with no regressions. — ✅ _Completed: 2026-10-22_

### Step 9.3 — Frontend ✅ DONE

- [x] **New route `/radar`** (`AppShell.tsx`), new sidebar entry "Live Aircraft Radar" (`Sidebar.tsx`, visible to every authenticated role like every other operational page). — ✅ _Completed: 2026-10-22_
- [x] **`LiveRadar.tsx`** — polls `GET /v1/live-positions` on the existing configurable interval (`usePolling()`); shows a disabled/no-credentials empty state, a count + last-updated line, and a persistent warning banner stating the Sandbox-data limitation (Step 9.1) whenever the feed is enabled. Clicking an aircraft on the plot opens a detail panel (callsign, flight, airline, registration/type, route, altitude, speed/vertical rate, heading, source, last update). — ✅ _Completed: 2026-10-22_
- [x] **`RadarPlot.tsx`** — hand-rolled SVG scatter (not a map library — see the caveats above), aircraft rotated by reported heading, hover tooltip via native `<title>`. — ✅ _Completed: 2026-10-22_
- [x] **`types.ts`/`api.ts`** — `LivePositionView`/`LivePositionsView` mirroring the backend response; `fetchLivePositions()`. — ✅ _Completed: 2026-10-22_
- [x] **Tests** — `LiveRadar.test.tsx` (2 cases: renders aircraft + sandbox warning from a mocked response; shows the disabled-feed state). — ✅ _Completed: 2026-10-22_
- [x] **Run it** — `npm run build`/`lint`/`test`: clean build, clean lint, all tests passing (14/14, up from 12), no regressions. — ✅ _Completed: 2026-10-22_

### Step 9.4 — Config, env vars, Docker wiring ✅ DONE

- [x] **Backend** — `ApiApplication` registers `Flightradar24Properties`; `application.yml`'s `dev` profile block reads `FLIGHTRADAR24_ENABLED`/`FLIGHTRADAR24_API_TOKEN`/`FLIGHTRADAR24_BOUNDS`/`FLIGHTRADAR24_CACHE_TTL_MS` (default off/blank/a box around OMDB/10s). `infra/docker-compose.yml`'s `api` service threads these through with the same safe-default pattern as every other feed. — ✅ _Completed: 2026-10-22_
- [x] **No build-time frontend flag needed** — unlike `VITE_DEV_AUTH_BYPASS`/`VITE_FLIGHTAWARE_ENABLED` (which gate build-time behavior), `enabled`/`hasCredentials` are reported live in `GET /v1/live-positions`'s own response, so the frontend reads them at runtime instead. — ✅ _Completed: 2026-10-22_
- [x] **Real token stays out of version control** — `infra/.env` (already gitignored) gained `FLIGHTRADAR24_ENABLED=true`/`FLIGHTRADAR24_API_TOKEN=<supplied token>`/`FLIGHTRADAR24_BOUNDS`, commented with the Sandbox-tier finding. **Never committed anywhere else.** — ✅ _Completed: 2026-10-22_

### Step 9.5 — Tests ✅ DONE

Covered inline under Steps 9.2/9.3 above.

### Step 9.6 — Live verification against real traffic ❌ BLOCKED

**The supplied token cannot be live-verified against real traffic — it is Sandbox-tier and returns fixed example data by design, not a bug this integration can work around.** Everything above is verified against that real-but-static response and the test suites — not against real DXB air traffic.

To complete this once a paid live-data plan is available:
1. Set `FLIGHTRADAR24_API_TOKEN` in `infra/.env` to the new token and `docker compose up -d --build api` from `infra/`.
2. Hit `GET /v1/live-positions` directly and confirm the returned aircraft actually change between calls and are plausibly near Dubai (lat ~25.25°N, lon ~55.36°E) when real DXB traffic exists.
3. Confirm whether the `bounds` query parameter actually filters results (compare a DXB-area box against a clearly different region's box) — if it doesn't filter as expected, adjust `Flightradar24ClientImpl`'s query construction (the hypothesized `airports=` filter noted during Step 9.1 research was never tried empirically, since Sandbox ignores it either way).
4. Once confirmed, remove this step's "Sandbox" caveats from `Flightradar24Properties`'s javadoc and `LiveRadar.tsx`'s warning banner — they should not linger once real filtering is verified.

**How to turn this off:**
1. Set `FLIGHTRADAR24_ENABLED=false` in `infra/.env` and `docker compose up -d --build api`. The `/radar` page then shows its "feed is disabled" empty state — no code change needed.
2. For full removal: delete `services/api/src/main/java/com/aeroops/radar/` and its test package, the `Flightradar24Properties` registration in `ApiApplication`, the `aeroops.flightradar24` block in `application.yml`, the `FLIGHTRADAR24_*` lines in `infra/docker-compose.yml`/`infra/.env`, and the frontend files (`LiveRadar.tsx`, `LiveRadar.test.tsx`, `RadarPlot.tsx`, the `/radar` route and sidebar entry, the `LivePositionView`/`LivePositionsView` types and `fetchLivePositions` in `api.ts`).
3. Every other feed (simulated, OpenSky, FlightAware) is entirely independent of this phase and is unaffected either way.
