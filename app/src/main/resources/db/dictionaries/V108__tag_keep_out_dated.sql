-- A normalized tag that keeps its works out keeps when the user said so and when the works it kept out were last
-- removed (owner, 2026-12-15: "task arguments are not allowed"), and waits for its works to be removed between the
-- two. Every tag that keeps its works out waits once: the tags the queue kept waiting before are not kept apart any
-- more, and their works kept now - none but those a removal cut short - are removed with the rest.
ALTER TABLE normalized_tag ADD COLUMN kept_out_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_tag ADD COLUMN works_removed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_tag ADD COLUMN removal_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN keeps_out AND
    (works_removed_at IS NULL OR works_removed_at < kept_out_at) THEN kept_out_at END);
UPDATE normalized_tag SET kept_out_at = CURRENT_TIMESTAMP WHERE keeps_out;
CREATE INDEX normalized_tag_removal_waits ON normalized_tag(removal_waits);
