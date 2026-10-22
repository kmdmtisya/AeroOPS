-- Retargets the dev-seed demo tenant's displayed airport identity to Dubai International
-- (OMDB/DXB), as the pilot airport for the OpenSky real-world flight-data adapter — see
-- com.aeroops.feed.opensky and docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.7. A new file
-- rather than editing V900 directly: V900 has already been applied against real local
-- Postgres volumes, and editing an already-applied migration's SQL breaks Flyway's checksum
-- validation on next startup for anyone with that volume.
--
-- The tenant_id primary key itself ('demo-airport') is intentionally left unchanged — it is
-- an internal identifier only, referenced by Keycloak's realm-export.json, docker-compose
-- defaults, and every existing backend test; renaming it has no user-visible benefit and a
-- real blast radius.
UPDATE airport_tenant
SET icao_code = 'OMDB',
    iata_code = 'DXB',
    name = 'Dubai International Airport',
    timezone = 'Asia/Dubai'
WHERE id = 'demo-airport';
