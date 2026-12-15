-- What the model that had not seen a graded work says of it is worked out by the dates of its own row (owner,
-- 2026-12-15: "task arguments are not allowed; only an anchor, and it must be a date"): when a page last asked for it
-- and when it was worked out, waiting between the two - no longer the work named in the task of the queue.
ALTER TABLE held_out_explained ADD COLUMN asked_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE held_out_explained ADD COLUMN explained_at TIMESTAMP WITH TIME ZONE;
-- What was worked out before was worked out as it was kept
UPDATE held_out_explained SET explained_at = CURRENT_TIMESTAMP;
ALTER TABLE held_out_explained ADD COLUMN explaining_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
    CASE WHEN asked_at IS NOT NULL AND (explained_at IS NULL OR explained_at < asked_at) THEN asked_at END);
CREATE INDEX held_out_explaining_waits ON held_out_explained(source, explaining_waits);
