-- Seeds a representative set of DXB's real gates/stands (confirmed against public airport
-- references: Terminal 1/Concourse D, Terminal 2/Concourse F, Terminal 3/Concourses A, B, C),
-- replacing the single ad-hoc "A1"/"T1" stand that existed only as unmigrated session-local
-- test data (never part of any committed migration). A representative subset — not DXB's
-- full real count of ~130+ gates — chosen to be enough to populate the stand diagram/timeline
-- meaningfully without an unscrollable wall of near-identical cards. See
-- docs/AEROOPS_EXECUTION_PLAN_PHASE6.md Step 6.8 for the real-world sourcing and limits.
--
-- Real DXB structure this reflects:
--   Terminal 1 / Concourse D  (D1-D17 real range)   -> seeded D1-D6
--   Terminal 2 / Concourse F  (F1-F12 real range)   -> seeded F1-F6, remote stands (no jetbridge, bussed)
--   Terminal 3 / Concourse A  (A1-A24 real range)   -> seeded A1-A8; A6/A7 remote (matches real A6/A7/A18/A19)
--   Terminal 3 / Concourse B  (B1-B32 real range)   -> seeded B1-B8; B1-B6 remote boarding lounges (matches real B1-B6)
--   Terminal 3 / Concourse C  (C1-C50 real range)   -> seeded C1-C8 (air bridge) + C29-C30 (remote, matches real C29-C50 remote block)
--
-- Any pre-existing stand_assignment/incident rows referencing the old ad-hoc stand are
-- removed first (ON DELETE has no CASCADE on these FKs, so the stand row itself can't be
-- deleted while referenced) — safe because that stand was never seeded by a committed
-- migration in the first place, only created ad-hoc during manual testing.
DELETE FROM stand_assignment WHERE tenant_id = 'demo-airport';
DELETE FROM incident WHERE tenant_id = 'demo-airport' AND stand_id IS NOT NULL;
DELETE FROM stand WHERE tenant_id = 'demo-airport';

-- terminal column holds "<terminal number> - Concourse <letter>[, remote]" (widened to
-- VARCHAR(48) by V7__widen_stand_terminal_column.sql to fit this) — rendered by the
-- frontend as "Terminal <this value>" (see apps/web/src/components/StandDiagram.tsx), so
-- it deliberately does NOT repeat the word "Terminal" itself.
INSERT INTO stand (id, tenant_id, code, terminal) VALUES
    ('d1000000-0000-0000-0000-000000000001', 'demo-airport', 'D1', '1 - Concourse D'),
    ('d1000000-0000-0000-0000-000000000002', 'demo-airport', 'D2', '1 - Concourse D'),
    ('d1000000-0000-0000-0000-000000000003', 'demo-airport', 'D3', '1 - Concourse D'),
    ('d1000000-0000-0000-0000-000000000004', 'demo-airport', 'D4', '1 - Concourse D'),
    ('d1000000-0000-0000-0000-000000000005', 'demo-airport', 'D5', '1 - Concourse D'),
    ('d1000000-0000-0000-0000-000000000006', 'demo-airport', 'D6', '1 - Concourse D'),

    ('f2000000-0000-0000-0000-000000000001', 'demo-airport', 'F1', '2 - Concourse F, remote'),
    ('f2000000-0000-0000-0000-000000000002', 'demo-airport', 'F2', '2 - Concourse F, remote'),
    ('f2000000-0000-0000-0000-000000000003', 'demo-airport', 'F3', '2 - Concourse F, remote'),
    ('f2000000-0000-0000-0000-000000000004', 'demo-airport', 'F4', '2 - Concourse F, remote'),
    ('f2000000-0000-0000-0000-000000000005', 'demo-airport', 'F5', '2 - Concourse F, remote'),
    ('f2000000-0000-0000-0000-000000000006', 'demo-airport', 'F6', '2 - Concourse F, remote'),

    ('a3000000-0000-0000-0000-000000000001', 'demo-airport', 'A1', '3 - Concourse A'),
    ('a3000000-0000-0000-0000-000000000002', 'demo-airport', 'A2', '3 - Concourse A'),
    ('a3000000-0000-0000-0000-000000000003', 'demo-airport', 'A3', '3 - Concourse A'),
    ('a3000000-0000-0000-0000-000000000004', 'demo-airport', 'A4', '3 - Concourse A'),
    ('a3000000-0000-0000-0000-000000000005', 'demo-airport', 'A5', '3 - Concourse A'),
    ('a3000000-0000-0000-0000-000000000006', 'demo-airport', 'A6', '3 - Concourse A, remote'),
    ('a3000000-0000-0000-0000-000000000007', 'demo-airport', 'A7', '3 - Concourse A, remote'),
    ('a3000000-0000-0000-0000-000000000008', 'demo-airport', 'A8', '3 - Concourse A'),

    ('b3000000-0000-0000-0000-000000000001', 'demo-airport', 'B1', '3 - Concourse B, remote'),
    ('b3000000-0000-0000-0000-000000000002', 'demo-airport', 'B2', '3 - Concourse B, remote'),
    ('b3000000-0000-0000-0000-000000000003', 'demo-airport', 'B3', '3 - Concourse B, remote'),
    ('b3000000-0000-0000-0000-000000000004', 'demo-airport', 'B4', '3 - Concourse B, remote'),
    ('b3000000-0000-0000-0000-000000000005', 'demo-airport', 'B5', '3 - Concourse B, remote'),
    ('b3000000-0000-0000-0000-000000000006', 'demo-airport', 'B6', '3 - Concourse B, remote'),
    ('b3000000-0000-0000-0000-000000000007', 'demo-airport', 'B7', '3 - Concourse B'),
    ('b3000000-0000-0000-0000-000000000008', 'demo-airport', 'B8', '3 - Concourse B'),

    ('c3000000-0000-0000-0000-000000000001', 'demo-airport', 'C1', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000002', 'demo-airport', 'C2', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000003', 'demo-airport', 'C3', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000004', 'demo-airport', 'C4', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000005', 'demo-airport', 'C5', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000006', 'demo-airport', 'C6', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000007', 'demo-airport', 'C7', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000008', 'demo-airport', 'C8', '3 - Concourse C'),
    ('c3000000-0000-0000-0000-000000000029', 'demo-airport', 'C29', '3 - Concourse C, remote'),
    ('c3000000-0000-0000-0000-000000000030', 'demo-airport', 'C30', '3 - Concourse C, remote');

-- Sample assignments against V900's two seeded synthetic flights, so Gates & Stands shows
-- some occupied stands rather than an all-vacant grid. SA1234 (lifecycle TURNAROUND,
-- scheduled on/off-block 07:00/07:45 on 2026-09-29) -> D1; SA5678 (lifecycle INBOUND,
-- scheduled on/off-block 08:00/08:45 same day) -> A2. Windows give a little margin either
-- side of the scheduled times, matching how a real assignment window would be entered.
INSERT INTO stand_assignment (id, tenant_id, flight_id, stand_id, window_start, window_end, status, override) VALUES
    ('a0000000-0000-0000-0000-000000000001', 'demo-airport',
     '11111111-1111-1111-1111-111111111111', 'd1000000-0000-0000-0000-000000000001',
     '2026-09-29T06:50:00Z', '2026-09-29T08:30:00Z', 'ACTIVE', false),
    ('a0000000-0000-0000-0000-000000000002', 'demo-airport',
     '22222222-2222-2222-2222-222222222222', 'a3000000-0000-0000-0000-000000000002',
     '2026-09-29T07:50:00Z', '2026-09-29T09:30:00Z', 'ACTIVE', false);
