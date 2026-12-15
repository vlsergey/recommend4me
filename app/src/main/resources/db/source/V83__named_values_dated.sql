-- The names of the authors some work still has by the name alone are keyed by the dates of the site's own key of the
-- name (owner, 2026-12-15: "task arguments are not allowed; only an anchor, and it must be a date"): when an item
-- written told the key while a work had its name alone, and when the works of the name were keyed, waiting between
-- the two - no longer the keys kept with the work of the queue.
ALTER TABLE facet_value ADD COLUMN name_told_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value ADD COLUMN name_keyed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value ADD COLUMN name_keying_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
    CASE WHEN name_told_at IS NOT NULL AND (name_keyed_at IS NULL OR name_keyed_at < name_told_at) THEN name_told_at END);
CREATE INDEX facet_value_name_keying ON facet_value(facet, name_keying_waits);
