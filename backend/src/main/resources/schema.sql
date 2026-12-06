-- =====================================================================
-- SEO Analysis Platform — schema
-- Idempotent and portable: runs on PostgreSQL/Supabase and on the H2
-- database used for local development and tests.
-- Canonical copy: database/migrations/V1__initial_schema.sql
-- =====================================================================

CREATE TABLE IF NOT EXISTS seo_audit (
    id             UUID PRIMARY KEY,
    url            VARCHAR(2048) NOT NULL,
    final_url      VARCHAR(2048),
    http_status    INTEGER,
    seo_score      INTEGER NOT NULL CHECK (seo_score BETWEEN 0 AND 100),
    critical_count INTEGER NOT NULL DEFAULT 0,
    warning_count  INTEGER NOT NULL DEFAULT 0,
    passed_count   INTEGER NOT NULL DEFAULT 0,
    page_title     VARCHAR(512),
    report_json    VARCHAR(1000000) NOT NULL,
    checked_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_seo_audit_checked_at ON seo_audit (checked_at);
CREATE INDEX IF NOT EXISTS idx_seo_audit_url ON seo_audit (url);

CREATE TABLE IF NOT EXISTS domain_metric_snapshot (
    id                UUID PRIMARY KEY,
    domain            VARCHAR(255) NOT NULL,
    provider          VARCHAR(64) NOT NULL,
    metric_name       VARCHAR(64) NOT NULL,
    domain_rank       INTEGER,
    referring_domains INTEGER,
    backlinks         BIGINT,
    referring_pages   INTEGER,
    recorded_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    fetched_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_domain_metric UNIQUE (domain, provider, metric_name, recorded_at)
);

CREATE INDEX IF NOT EXISTS idx_domain_metric_lookup
    ON domain_metric_snapshot (domain, provider, recorded_at);

CREATE TABLE IF NOT EXISTS keyword_tracker (
    id              UUID PRIMARY KEY,
    keyword_key     VARCHAR(64) NOT NULL UNIQUE,
    keyword         VARCHAR(255) NOT NULL,
    target_domain   VARCHAR(255) NOT NULL,
    location_code   VARCHAR(16) NOT NULL,
    location_name   VARCHAR(64) NOT NULL,
    language_code   VARCHAR(16) NOT NULL,
    language_name   VARCHAR(64) NOT NULL,
    device          VARCHAR(16) NOT NULL,
    depth_checked   INTEGER NOT NULL DEFAULT 100,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_checked_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_keyword_tracker_domain ON keyword_tracker (target_domain);

CREATE TABLE IF NOT EXISTS keyword_ranking (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tracker_id        UUID NOT NULL REFERENCES keyword_tracker (id) ON DELETE CASCADE,
    checked_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    position          INTEGER,
    found             BOOLEAN NOT NULL DEFAULT FALSE,
    depth_checked     INTEGER NOT NULL,
    previous_position INTEGER,
    change            INTEGER,
    result_url        VARCHAR(2048),
    result_title      VARCHAR(512),
    result_snippet    VARCHAR(1000000),
    provider          VARCHAR(64) NOT NULL DEFAULT 'dataforseo',
    serp_features     VARCHAR(4000),
    CONSTRAINT uq_keyword_ranking UNIQUE (tracker_id, checked_at)
);

CREATE INDEX IF NOT EXISTS idx_keyword_ranking_history
    ON keyword_ranking (tracker_id, checked_at);
CREATE INDEX IF NOT EXISTS idx_keyword_ranking_checked_at
    ON keyword_ranking (checked_at);
