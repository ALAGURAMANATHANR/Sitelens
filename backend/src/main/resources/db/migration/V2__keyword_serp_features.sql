-- Store the SERP surfaces observed with a rank observation.
-- Comma-separated stable keys (for example: featured_snippet,people_also_ask).
ALTER TABLE keyword_ranking ADD COLUMN IF NOT EXISTS serp_features VARCHAR(4000);
