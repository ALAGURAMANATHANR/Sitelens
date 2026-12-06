CREATE TABLE IF NOT EXISTS openseo_domain_overview (
    id                  UUID PRIMARY KEY,
    domain              VARCHAR(255) NOT NULL,
    provider            VARCHAR(64),
    source              VARCHAR(64) NOT NULL,
    status              VARCHAR(24) NOT NULL,
    authority_score     INTEGER,
    referring_domains   INTEGER,
    backlinks           BIGINT,
    referring_pages     INTEGER,
    unavailable_reason  VARCHAR(512),
    fetched_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_openseo_overview_status CHECK (status IN ('LIVE', 'CACHED', 'UNAVAILABLE'))
);

CREATE INDEX IF NOT EXISTS idx_openseo_overview_domain_fetched
    ON openseo_domain_overview (domain, fetched_at);

CREATE TABLE IF NOT EXISTS openseo_backlink_metrics (
    id                  UUID PRIMARY KEY,
    domain              VARCHAR(255) NOT NULL,
    provider            VARCHAR(64),
    source              VARCHAR(64) NOT NULL,
    status              VARCHAR(24) NOT NULL,
    referring_domains   INTEGER,
    backlinks           BIGINT,
    referring_pages     INTEGER,
    outbound_domains    BIGINT,
    toxicity_score      INTEGER,
    fetched_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_openseo_backlinks_status CHECK (status IN ('LIVE', 'CACHED', 'UNAVAILABLE')),
    CONSTRAINT chk_openseo_toxicity_score CHECK (toxicity_score IS NULL OR toxicity_score BETWEEN 0 AND 100)
);

CREATE INDEX IF NOT EXISTS idx_openseo_backlinks_domain_fetched
    ON openseo_backlink_metrics (domain, fetched_at);