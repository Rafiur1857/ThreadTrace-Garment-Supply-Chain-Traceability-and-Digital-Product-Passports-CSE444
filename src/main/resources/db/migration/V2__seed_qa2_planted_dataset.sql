-- ============================================================================
-- ThreadTrace QA2 Seeded Dataset with 4 Planted Compliance Problems:
-- 1. Valid End-to-End Lot Chain (LOT-YARN-101 -> LOT-FAB-102 -> LOT-CUT-103 -> LOT-CTN-104)
-- 2. Planted Problem #1: Over-claimed Recycled Content (LOT-OVERCLAIM-202 claims 80% recycled from 30% input)
-- 3. Planted Problem #2: Expired Certificate (CERT-EXP-900 expired in 2025 attached to LOT-EXPCERT-301)
-- 4. Planted Problem #3: Cutting Loss Beyond 12% Limit (LOT-HIGHLOSS-401 loses 20% mass during CUT)
-- 5. Planted Problem #4: Orphan Lot (LOT-ORPHAN-501 has no RECEIVE event and no parent lineage)
-- ============================================================================

INSERT INTO parties (id, party_code, name, party_type, country_code, public_region, brand_tenant_id, unit_price_usd, exact_address, worker_count)
VALUES
  ('11111111-1111-1111-1111-111111111101', 'SUP-SPIN-BD01', 'Padma Organic Spinning Mills Ltd.', 'SPINNING_MILL', 'BD', 'Narayanganj', 'NORDIC-BRAND', 4.8500, 'Plot 14, BSCIC Industrial Estate, Narayanganj-1400', 640),
  ('11111111-1111-1111-1111-111111111102', 'FAC-GAR-BD02', 'Gazipur Green Apparels Ltd.', 'GARMENT_FACTORY', 'BD', 'Gazipur', 'NORDIC-BRAND', 9.2000, 'Holding 88, Ward 3, Tongi Industrial Zone, Gazipur-1710', 1850),
  ('11111111-1111-1111-1111-111111111103', 'FAC-GAR-BD03', 'Chattogram Eco Knitwear Ltd.', 'GARMENT_FACTORY', 'BD', 'Chattogram', 'ALPINE-BRAND', 8.7500, 'Sector 5, CEPZ, South Halishahar, Chattogram-4223', 1420);

INSERT INTO facilities (id, party_id, facility_code, facility_name, facility_type, country_code, public_city, exact_address, worker_count)
VALUES
  ('22222222-2222-2222-2222-222222222201', '11111111-1111-1111-1111-111111111101', 'FAC-NAR-SPIN1', 'Padma Spinning Unit 1', 'SPINNING_MILL', 'BD', 'Narayanganj', 'Plot 14, BSCIC Industrial Estate, Narayanganj-1400', 640),
  ('22222222-2222-2222-2222-222222222202', '11111111-1111-1111-1111-111111111102', 'FAC-GAZ-SEW1', 'Gazipur Green Sewing & Packing Plant', 'GARMENT_FACTORY', 'BD', 'Gazipur', 'Holding 88, Ward 3, Tongi Industrial Zone, Gazipur-1710', 1850),
  ('22222222-2222-2222-2222-222222222203', '11111111-1111-1111-1111-111111111103', 'FAC-CTG-KNIT1', 'Chattogram Eco Knit Plant', 'GARMENT_FACTORY', 'BD', 'Chattogram', 'Sector 5, CEPZ, South Halishahar, Chattogram-4223', 1420);

INSERT INTO evidence_documents (id, certificate_code, party_id, certificate_type, issuer, scope_description, certified_claim_type, valid_from, valid_until, storage_key, file_name, content_sha256, status)
VALUES
  ('33333333-3333-3333-3333-333333333301', 'CERT-GOTS-2027-OK', '11111111-1111-1111-1111-111111111101', 'GOTS_ORGANIC', 'Control Union Certifications', '100% Organic Cotton Combed Yarn', 'ORGANIC', '2025-01-01', '2027-12-31', 'CERT-GOTS-2027-OK.pdf', 'gots_valid.pdf', 'a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2', 'ACTIVE'),
  ('33333333-3333-3333-3333-333333333302', 'CERT-GRS-2027-OK', '11111111-1111-1111-1111-111111111101', 'GRS_RECYCLED', 'Intertek Sustainability', '30% Recycled Cotton Blend', 'RECYCLED', '2025-01-01', '2027-12-31', 'CERT-GRS-2027-OK.pdf', 'grs_valid.pdf', 'b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3', 'ACTIVE'),
  ('33333333-3333-3333-3333-333333333303', 'CERT-EXP-900', '11111111-1111-1111-1111-111111111101', 'GOTS_ORGANIC', 'Control Union Certifications', 'Expired Organic Certificate (Planted QA2)', 'ORGANIC', '2023-01-01', '2025-01-15', 'CERT-EXP-900.pdf', 'gots_expired.pdf', 'c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4', 'EXPIRED');
