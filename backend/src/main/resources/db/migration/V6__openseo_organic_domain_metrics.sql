ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS location_code VARCHAR(16) NOT NULL DEFAULT '2840';

ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS language_code VARCHAR(16) NOT NULL DEFAULT 'en';

ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS organic_traffic BIGINT;

ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS organic_keywords BIGINT;

ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS organic_provider VARCHAR(64);

ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS organic_source VARCHAR(64) NOT NULL DEFAULT 'unavailable';

ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS organic_status VARCHAR(24) NOT NULL DEFAULT 'UNAVAILABLE';

ALTER TABLE openseo_domain_overview
    ADD COLUMN IF NOT EXISTS organic_unavailable_reason VARCHAR(512);

ALTER TABLE openseo_domain_overview
    ADD CONSTRAINT chk_openseo_organic_status
    CHECK (organic_status IN ('LIVE', 'CACHED', 'UNAVAILABLE'));

CREATE INDEX IF NOT EXISTS idx_openseo_overview_market_fetched
    ON openseo_domain_overview (domain, location_code, language_code, fetched_at);
