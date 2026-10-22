-- V2's stand.terminal was sized VARCHAR(16) for a short label like "T1". Widening it to
-- accommodate a real airport's actual terminal/concourse naming (e.g. "T3 Concourse B,
-- remote") without truncating or erroring — the dev-seed DXB stand set
-- (db/dev-seed/V902__seed_dxb_stands.sql) is the first data that needs more than 16 chars.
-- A plain widen is backward compatible: existing short values are untouched, and this
-- never shrinks a column that already has data in it.
ALTER TABLE stand ALTER COLUMN terminal TYPE VARCHAR(48);
