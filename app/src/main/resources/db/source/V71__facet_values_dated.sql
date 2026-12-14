-- The date the site's name of a facet's value, and what it says the value means, last changed (owner, 2026-12-14: the
-- vectors of the names of the sites' fandoms made of what changed, by the dates, never every name read to find it), set
-- by the write that changes it. The rows written before have none: read first, once, by the reading in the order of the
-- changes, as written before every date.
ALTER TABLE facet_value ADD COLUMN changed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value_description ADD COLUMN changed_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX facet_value_changed ON facet_value(facet, changed_at, value_key);
CREATE INDEX facet_value_description_changed ON facet_value_description(facet, changed_at, value_key);
