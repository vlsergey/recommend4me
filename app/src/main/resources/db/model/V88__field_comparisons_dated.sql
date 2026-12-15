-- The methods of a facet are compared by the dates of the comparison's own row (owner, 2026-12-15: "task arguments
-- are not allowed; only an anchor, and it must be a date"): when the user asked for it and when it was compared,
-- waiting between the two - no longer the facet named in the task of the queue.
ALTER TABLE comparison ADD COLUMN asked_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE comparison ADD COLUMN compared_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE comparison ADD COLUMN comparing_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
    CASE WHEN asked_at IS NOT NULL AND (compared_at IS NULL OR compared_at < asked_at) THEN asked_at END);
CREATE INDEX comparison_comparing_waits ON comparison(kind, comparing_waits);
