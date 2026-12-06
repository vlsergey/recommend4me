-- THE RATING IN THE SITE'S OWN WORD (owner, 2026-12-06: "the values are kept in the database in the form closest to
-- the site"): a work's rating is one of the site's four, a column of the item's row (item/ItemFacetColumns.kt); the
-- steps of the age rating each lets, the plugin's word of it, read with the work's values, never kept (Aff.schema). The
-- steps kept turned back to the word they were written of — G and PG-13 of "SFW" alone —, and their rows go.
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating ENUM('SFW', 'Adult', 'Adult +', 'Adult ++');
UPDATE item SET facet_rating = 'SFW'
    WHERE internal_id IN (SELECT item_id FROM item_facet WHERE facet = 'age-rating-site' AND value_key = 'g');
UPDATE item SET facet_rating = 'Adult'
    WHERE internal_id IN (SELECT item_id FROM item_facet WHERE facet = 'age-rating-site' AND value_key = 'r');
UPDATE item SET facet_rating = 'Adult +'
    WHERE internal_id IN (SELECT item_id FROM item_facet WHERE facet = 'age-rating-site' AND value_key = 'nc-17');
UPDATE item SET facet_rating = 'Adult ++'
    WHERE internal_id IN (SELECT item_id FROM item_facet WHERE facet = 'age-rating-site' AND value_key = 'nc-21');
DELETE FROM item_facet WHERE facet IN ('age-rating-site', 'age-rating');
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
