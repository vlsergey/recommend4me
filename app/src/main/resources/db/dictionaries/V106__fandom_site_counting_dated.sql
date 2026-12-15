-- A site's fandom keeps when the works naming it last changed and when they were last counted (owner, 2026-12-15:
-- "task arguments are not allowed"), and waits to be counted between the two - one never counted, since it was bound.
-- Every one waits once: the fandoms the queue kept waiting before are not kept apart any more, and are counted with the
-- rest.
ALTER TABLE fandom_site ADD COLUMN works_changed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE fandom_site ADD COLUMN works_counted_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE fandom_site ADD COLUMN counting_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN
    works_counted_at IS NULL THEN COALESCE(works_changed_at, bound_at) WHEN works_counted_at < works_changed_at THEN
    works_changed_at END);
CREATE INDEX fandom_site_counting_waits ON fandom_site(counting_waits);
