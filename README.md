# AeroOps

Airport operations intelligence and collaboration platform. See `docs/` for the full
proposal (`AEROOPS_SOLUTION_INTENT.md`, `AEROOPS_PROJECT_PLAN.md`,
`AEROOPS_SYSTEM_DESIGN.md`, `AEROOPS_IMPLEMENTATION_PLAN.md`) and the working
checklist in `docs/AEROOPS_DEVELOPMENT_ROADMAP.md`.

This repository implements roadmap Phases 2–5 (tenant-isolated OIDC-authenticated
API, flight/stand/turnaround/incident operational core, rule-based delay risk,
cross-tenant security and failure testing — see `docs/AEROOPS_EXECUTION_PLAN*.md`)
plus a Phase 6 web portal: a themed, chart-rich AOCC single-page app covering
Operations Overview, Flights, Gates & Stands, Aircraft Turnaround, Incidents &
Exceptions, Analytics & Reports, and (as an explicit "not available" state) an AI
Operations Copilot gated on a security review that has not happened. See
`docs/AEROOPS_EXECUTION_PLAN_PHASE6.md` for the portal's own detail.

Flight data is either fully synthetic (`SimulatedFeedScheduler`, dev-only) or, when
explicitly enabled, pulled from OpenSky Network's real public flight-tracking data
for one pilot airport (Dubai/OMDB — see `com.aeroops.feed.opensky` and
`docs/AEROOPS_EXECUTION_PLAN_PHASE6.md` Step 6.7). Neither is an approved
operational partner feed, and stand/turnaround/incident data is always synthetic
regardless of which flight source is active — a persistent "Demo data" banner in
the web client says so; check each flight's own Source field for per-record
provenance. No external writeback exists; G0/G1 business approval and an external
security review have not happened. See the roadmap for what comes next.

## Layout

```
/apps/web                 React + TypeScript AOCC web client
/services/api             Spring Boot modular backend
/packages/contracts       JSON Schema event contracts
/infra                    docker-compose.yml, Keycloak realm
/tests/fixtures           synthetic flight fixtures
/docs                     planning docs and roadmap
```

## Run locally

Requires Docker Desktop. No local JDK or Maven install is needed — the API is
built inside its own Docker image.

```sh
docker compose -f infra/docker-compose.yml up --build
```

This starts PostgreSQL (migrated with `services/api/src/main/resources/db/migration`),
Keycloak (realm imported from `infra/keycloak/realm-export.json`), the API on
host port `:8082` (container port 8080 — remapped to avoid clashing with other
local projects), and the web client on `:5173`.

Get a token for the seeded demo user and call the API:

```sh
curl -X POST http://localhost:8081/realms/aeroops/protocol/openid-connect/token \
  -d "client_id=aeroops-web" \
  -d "grant_type=password" \
  -d "username=demo.controller" \
  -d "password=demo"

curl http://localhost:8082/v1/flights -H "Authorization: Bearer <access_token>"
```

The demo user is scoped to tenant `demo-airport`, which is seeded (dev profile
only) with the two synthetic flights in `tests/fixtures/`.

## Run tests

```sh
cd services/api
mvn verify
```

(Requires a local JDK 21 + Maven, or run inside the `maven:3.9-eclipse-temurin-21`
Docker image if none is installed.)
