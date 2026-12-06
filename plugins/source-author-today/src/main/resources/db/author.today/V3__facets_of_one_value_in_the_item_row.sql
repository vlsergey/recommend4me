-- THE FACETS AUTHOR.TODAY GIVES A WORK ONE VALUE OF AT MOST — its status — the site's own word kept of a status not
-- standard, so a text —, whether it is paid and whether bought — in columns of the item's row
-- (item/ItemFacetColumns.kt, SingleFacets.columnOf), not in rows of item_facet (owner, 2026-12-06: "direction, age
-- rating, status are all singular: columns of the table of the works, not a table of key/key/value; maybe even an
-- enum"). A closed list of values an ENUM, a value the site gives otherwise refused as it is written. A work's value
-- moved, the first the site listed of a file whose work had more; then the rows go.
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status CHARACTER VARYING(500);
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_paid ENUM('yes');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_bought ENUM('yes');
UPDATE item SET
    facet_status = (SELECT value_key FROM item_facet f WHERE f.item_id = item.internal_id AND f.facet = 'status'
        ORDER BY f.position FETCH FIRST ROW ONLY),
    facet_paid = (SELECT value_key FROM item_facet f WHERE f.item_id = item.internal_id AND f.facet = 'paid'
        ORDER BY f.position FETCH FIRST ROW ONLY),
    facet_bought = (SELECT value_key FROM item_facet f WHERE f.item_id = item.internal_id AND f.facet = 'bought'
        ORDER BY f.position FETCH FIRST ROW ONLY);
DELETE FROM item_facet WHERE facet IN ('status', 'paid', 'bought');
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
CREATE INDEX IF NOT EXISTS item_by_facet_paid ON item(facet_paid);
CREATE INDEX IF NOT EXISTS item_by_facet_bought ON item(facet_bought);
