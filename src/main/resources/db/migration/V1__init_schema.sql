-- ============================================================================
-- ThreadTrace Digital Product Passport (CSE 444 Project 4)
-- V1__init_schema.sql: Core Relational & Lineage Graph Schema
-- ============================================================================

CREATE TABLE parties (
    id UUID PRIMARY KEY,
    party_code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    party_type VARCHAR(40) NOT NULL,
    country_code VARCHAR(8) NOT NULL,
    public_region VARCHAR(120) NOT NULL,
    brand_tenant_id VARCHAR(64),
    -- Confidential fields (must NEVER appear in PUBLIC views - FR8, QA3)
    unit_price_usd NUMERIC(12, 4),
    exact_address VARCHAR(400),
    worker_count INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE facilities (
    id UUID PRIMARY KEY,
    party_id UUID NOT NULL REFERENCES parties(id),
    facility_code VARCHAR(64) NOT NULL UNIQUE,
    facility_name VARCHAR(200) NOT NULL,
    facility_type VARCHAR(40) NOT NULL,
    country_code VARCHAR(8) NOT NULL,
    public_city VARCHAR(120) NOT NULL,
    -- Confidential fields (FR8, QA3)
    exact_address VARCHAR(400) NOT NULL,
    worker_count INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE production_lines (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id),
    line_code VARCHAR(64) NOT NULL UNIQUE,
    process_type VARCHAR(40) NOT NULL,
    daily_capacity_pieces INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE lots (
    id UUID PRIMARY KEY,
    lot_number VARCHAR(80) NOT NULL UNIQUE,
    style_code VARCHAR(64) NOT NULL,
    brand_tenant_id VARCHAR(64) NOT NULL,
    facility_id UUID NOT NULL REFERENCES facilities(id),
    material_description VARCHAR(255) NOT NULL,
    fiber_composition VARCHAR(255) NOT NULL,
    lifecycle_status VARCHAR(32) NOT NULL,
    current_quantity NUMERIC(14, 4) NOT NULL,
    unit_of_measure VARCHAR(20) NOT NULL,
    equivalent_mass_kg NUMERIC(14, 4) NOT NULL,
    piece_count INTEGER NOT NULL DEFAULT 0,
    claimed_organic_pct NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    claimed_recycled_pct NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    verified_organic_pct NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    verified_recycled_pct NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    compliance_flagged BOOLEAN NOT NULL DEFAULT FALSE,
    compliance_flag_reason VARCHAR(500),
    latest_event_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE lot_events (
    id UUID PRIMARY KEY,
    lot_id UUID NOT NULL REFERENCES lots(id),
    sequence_no INTEGER NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    process_step VARCHAR(40) NOT NULL,
    facility_id UUID NOT NULL REFERENCES facilities(id),
    production_line_id UUID REFERENCES production_lines(id),
    input_quantity NUMERIC(14, 4) NOT NULL,
    output_quantity NUMERIC(14, 4) NOT NULL,
    unit_of_measure VARCHAR(20) NOT NULL,
    input_mass_kg NUMERIC(14, 4) NOT NULL,
    output_mass_kg NUMERIC(14, 4) NOT NULL,
    output_pieces INTEGER NOT NULL DEFAULT 0,
    water_liters NUMERIC(14, 4) NOT NULL DEFAULT 0.00,
    energy_kwh NUMERIC(14, 4) NOT NULL DEFAULT 0.00,
    notes VARCHAR(500),
    prev_event_hash VARCHAR(64) NOT NULL,
    event_hash VARCHAR(64) NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_lot_event_seq UNIQUE (lot_id, sequence_no)
);

-- Directed Acyclic Graph (DAG) Adjacency Table for Splits (1->N) and Merges (N->1)
CREATE TABLE lot_lineage_edges (
    id UUID PRIMARY KEY,
    parent_lot_id UUID NOT NULL REFERENCES lots(id),
    child_lot_id UUID NOT NULL REFERENCES lots(id),
    event_id UUID NOT NULL REFERENCES lot_events(id),
    process_step VARCHAR(40) NOT NULL,
    contributed_mass_kg NUMERIC(14, 4) NOT NULL,
    contributed_pieces INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_lineage_edge UNIQUE (parent_lot_id, child_lot_id, event_id)
);

-- High-Speed Covering Indexes for QA1 (< 2s trace across 200k lots and 2M events)
CREATE INDEX idx_lineage_backward ON lot_lineage_edges (child_lot_id, parent_lot_id)
    INCLUDE (event_id, process_step, contributed_mass_kg, contributed_pieces);

CREATE INDEX idx_lineage_forward ON lot_lineage_edges (parent_lot_id, child_lot_id)
    INCLUDE (event_id, process_step, contributed_mass_kg, contributed_pieces);

CREATE INDEX idx_lot_events_lot_seq ON lot_events (lot_id, sequence_no ASC);
CREATE INDEX idx_lots_brand_style ON lots (brand_tenant_id, style_code);

-- Evidence Certificates & Test Reports (FR5)
CREATE TABLE evidence_documents (
    id UUID PRIMARY KEY,
    certificate_code VARCHAR(80) NOT NULL UNIQUE,
    party_id UUID NOT NULL REFERENCES parties(id),
    certificate_type VARCHAR(64) NOT NULL,
    issuer VARCHAR(160) NOT NULL,
    scope_description VARCHAR(400) NOT NULL,
    certified_claim_type VARCHAR(32) NOT NULL,
    valid_from DATE NOT NULL,
    valid_until DATE NOT NULL,
    storage_key VARCHAR(400) NOT NULL,
    file_name VARCHAR(200) NOT NULL,
    content_sha256 VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE lot_evidence_links (
    id UUID PRIMARY KEY,
    lot_id UUID NOT NULL REFERENCES lots(id),
    evidence_id UUID NOT NULL REFERENCES evidence_documents(id),
    linked_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_lot_evidence UNIQUE (lot_id, evidence_id)
);

CREATE INDEX idx_evidence_expiry ON evidence_documents (valid_until, status);
CREATE INDEX idx_lot_evidence_lot ON lot_evidence_links (lot_id);

-- Versioned Digital Product Passports Read Model (FR7, FR8, QA4, QA5)
CREATE TABLE passport_versions (
    id UUID PRIMARY KEY,
    passport_uid VARCHAR(80) NOT NULL,
    shipment_lot_id UUID NOT NULL REFERENCES lots(id),
    style_code VARCHAR(64) NOT NULL,
    brand_tenant_id VARCHAR(64) NOT NULL,
    version_number INTEGER NOT NULL,
    is_current BOOLEAN NOT NULL DEFAULT TRUE,
    public_json TEXT NOT NULL,
    brand_json TEXT NOT NULL,
    auditor_json TEXT NOT NULL,
    etag_hash VARCHAR(64) NOT NULL,
    published_reason VARCHAR(255) NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_passport_version UNIQUE (passport_uid, version_number)
);

CREATE INDEX idx_passport_uid_current ON passport_versions (passport_uid, is_current);
CREATE INDEX idx_passport_lot ON passport_versions (shipment_lot_id);
