-- What a site says of its tags between them - a synonym of a tag, a tag under another - keeps when it was told anew and
-- when the tags were related by it (owner, 2026-12-15: "task arguments are not allowed"), and waits to relate them
-- between the two; a site's tag bound anew tells its relations again. What was told before waits for nothing: it was
-- related once as it was told, the queue keeping none left (none was planned as this was written), and what the user
-- said after it stands.
ALTER TABLE facet_value_synonym ADD COLUMN told_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value_synonym ADD COLUMN related_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value_synonym ADD COLUMN relating_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN
    related_at IS NULL OR related_at < told_at THEN told_at END);
CREATE INDEX facet_value_synonym_relating ON facet_value_synonym(facet, relating_waits);
ALTER TABLE facet_value_parent ADD COLUMN told_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value_parent ADD COLUMN related_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value_parent ADD COLUMN relating_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN
    related_at IS NULL OR related_at < told_at THEN told_at END);
CREATE INDEX facet_value_parent_relating ON facet_value_parent(facet, relating_waits);
