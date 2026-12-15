-- A word "different" on two works keeps when it was last checked against their series (owner, 2026-12-15: "task
-- arguments are not allowed"), and waits while it was said after it, or never checked - a work of the two going into
-- another series makes it so: a word on two works of one series is taken back. Every word waits once: the works the
-- queue kept waiting before are not kept apart any more, and every word is read with them.
ALTER TABLE normalized_work_relation ADD COLUMN series_checked_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_work_relation ADD COLUMN series_check_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE
    WHEN kind = 'DIFFERENT' AND (series_checked_at IS NULL OR series_checked_at < said_at) THEN said_at END);
CREATE INDEX normalized_work_relation_series_check ON normalized_work_relation(series_check_waits);
