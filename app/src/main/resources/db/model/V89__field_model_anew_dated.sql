-- A facet's model is fitted anew, as the user asked, by the dates of its own row (owner, 2026-12-15: "task arguments
-- are not allowed; only an anchor, and it must be a date"): when the user asked and when it was fitted anew, waiting
-- between the two - no longer the facet named in the task of the queue.
ALTER TABLE facet_suggester ADD COLUMN anew_asked_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_suggester ADD COLUMN anew_fitted_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_suggester ADD COLUMN anew_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
    CASE WHEN anew_asked_at IS NOT NULL AND (anew_fitted_at IS NULL OR anew_fitted_at < anew_asked_at)
    THEN anew_asked_at END);
CREATE INDEX facet_suggester_anew_waits ON facet_suggester(source, anew_waits);
