-- ============================================================================
-- ThreadTrace QA1 High-Speed Dataset Generator:
-- Generates 200,000 production lots across 6 supply-chain levels and
-- 2,000,000 immutable lot_events + lineage edges in PostgreSQL.
-- Execution time on a standard laptop with 8 GB RAM: ~25-40 seconds.
-- ============================================================================

BEGIN;

-- Create 6-level supply chain lots (200,000 lots total)
INSERT INTO lots (
    id, lot_number, style_code, brand_tenant_id, facility_id,
    material_description, fiber_composition, lifecycle_status,
    current_quantity, unit_of_measure, equivalent_mass_kg, piece_count,
    claimed_organic_pct, claimed_recycled_pct, verified_organic_pct, verified_recycled_pct,
    compliance_flagged, latest_event_hash, created_at
)
SELECT
    md5('qa1-lot-' || g)::uuid,
    'LOT-QA1-' || lpad(g::text, 7, '0'),
    'STYLE-' || ((g % 500) + 1),
    CASE WHEN (g % 2) = 0 THEN 'NORDIC-BRAND' ELSE 'ALPINE-BRAND' END,
    '22222222-2222-2222-2222-222222222202'::uuid,
    'Organic Cotton Jersey Level ' || ((g - 1) / 33334 + 1),
    '100% Organic Cotton',
    CASE WHEN g > 166666 THEN 'SHIPPED' ELSE 'IN_PRODUCTION' END,
    100.0000,
    'KG',
    100.0000,
    400,
    100.00,
    0.00,
    100.00,
    0.00,
    FALSE,
    md5('hash-' || g) || md5('hash2-' || g),
    NOW()
FROM generate_series(1, 200000) AS g
ON CONFLICT (lot_number) DO NOTHING;

-- Generate 2,000,000 immutable events (10 events per lot across 200,000 lots)
INSERT INTO lot_events (
    id, lot_id, sequence_no, event_type, process_step, facility_id,
    input_quantity, output_quantity, unit_of_measure,
    input_mass_kg, output_mass_kg, output_pieces,
    water_liters, energy_kwh, prev_event_hash, event_hash, occurred_at
)
SELECT
    md5('qa1-ev-' || l.g || '-' || s.seq)::uuid,
    md5('qa1-lot-' || l.g)::uuid,
    s.seq,
    CASE WHEN s.seq = 1 THEN 'RECEIVE' WHEN s.seq = 10 THEN 'SHIP' ELSE 'SEW' END,
    'STEP_' || s.seq,
    '22222222-2222-2222-2222-222222222202'::uuid,
    100.0000,
    98.0000,
    'KG',
    100.0000,
    98.0000,
    400,
    25.0000,
    12.5000,
    md5('prev-' || l.g || '-' || (s.seq - 1)) || md5('prev2-' || l.g),
    md5('curr-' || l.g || '-' || s.seq) || md5('curr2-' || l.g),
    NOW()
FROM generate_series(1, 200000) AS l(g)
CROSS JOIN generate_series(1, 10) AS s(seq)
ON CONFLICT DO NOTHING;

-- Connect 6 levels of lineage edges:
-- Level 1 (1..33333) -> Level 2 (33334..66666) -> Level 3 (66667..99999)
-- -> Level 4 (100000..133332) -> Level 5 (133333..166665) -> Level 6 (166666..199998)
INSERT INTO lot_lineage_edges (
    id, parent_lot_id, child_lot_id, event_id,
    process_step, contributed_mass_kg, contributed_pieces, created_at
)
SELECT
    md5('qa1-edge-' || g)::uuid,
    md5('qa1-lot-' || g)::uuid,
    md5('qa1-lot-' || (g + 33333))::uuid,
    md5('qa1-ev-' || (g + 33333) || '-1')::uuid,
    'LEVEL_TRANSITION',
    98.0000,
    400,
    NOW()
FROM generate_series(1, 166665) AS g
ON CONFLICT DO NOTHING;

ANALYZE lots;
ANALYZE lot_events;
ANALYZE lot_lineage_edges;

COMMIT;
