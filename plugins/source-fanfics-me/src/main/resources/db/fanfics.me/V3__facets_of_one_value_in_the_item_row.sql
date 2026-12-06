-- THE FACETS FANFICS.ME GIVES A WORK ONE VALUE OF AT MOST — its direction, age rating and status — in columns of the
-- item's row (item/ItemFacetColumns.kt, SingleFacets.columnOf), not in rows of item_facet (owner, 2026-12-06:
-- "direction, age rating, status are all singular: columns of the table of the works, not a table of key/key/value;
-- maybe even an enum"). A closed list of values an ENUM, a value the site gives otherwise refused as it is written. A
-- work's value moved, the first the site listed of a file whose work had more; then the rows go.
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_direction ENUM('gen', 'het', 'slash', 'femslash', 'mixed', 'other', 'article');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_age_rating_site ENUM('g', 'pg-13', 'r', 'nc-17', 'nc-21');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status ENUM('finished', 'in-progress', 'frozen');
UPDATE item SET
    facet_direction = (SELECT value_key FROM item_facet f WHERE f.item_id = item.internal_id AND f.facet = 'direction'
        ORDER BY f.position FETCH FIRST ROW ONLY),
    facet_age_rating_site = (SELECT value_key FROM item_facet f WHERE f.item_id = item.internal_id AND f.facet = 'age-rating-site'
        ORDER BY f.position FETCH FIRST ROW ONLY),
    facet_status = (SELECT value_key FROM item_facet f WHERE f.item_id = item.internal_id AND f.facet = 'status'
        ORDER BY f.position FETCH FIRST ROW ONLY);
DELETE FROM item_facet WHERE facet IN ('direction', 'age-rating-site', 'status');
CREATE INDEX IF NOT EXISTS item_by_facet_direction ON item(facet_direction);
CREATE INDEX IF NOT EXISTS item_by_facet_age_rating_site ON item(facet_age_rating_site);
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
