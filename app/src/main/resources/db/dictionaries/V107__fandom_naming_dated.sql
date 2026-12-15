-- A normalized fandom keeps when its sites' fandoms last changed - bound to it, unbound, renamed - and when its name was
-- last worked out of them (owner, 2026-12-15: "task arguments are not allowed"), and waits to be named between the two.
-- Every one waits once: the fandoms the queue kept waiting before are not kept apart any more, and are named with the
-- rest.
ALTER TABLE fandom ADD COLUMN sites_changed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE fandom ADD COLUMN named_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE fandom ADD COLUMN naming_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN named_at IS NULL OR
    named_at < sites_changed_at THEN sites_changed_at END);
UPDATE fandom SET sites_changed_at = CURRENT_TIMESTAMP;
CREATE INDEX fandom_naming_waits ON fandom(naming_waits);
