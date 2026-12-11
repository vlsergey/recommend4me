-- version 3
-- WHAT MOLWE'S MIGRATIONS (db/molwe) LEAVE on the application's schema of a source's file: a new file made so at
-- once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of older files
-- never run on it. A new migration of db/molwe changes this file too.

-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_notes CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_pairings_line CHARACTER VARYING;

-- The facets Molwe gives a work one value of at most — its direction, age rating and status — in columns of the item's
-- row (item/ItemFacetColumns.kt, SingleFacets.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_direction ENUM('gen', 'het', 'slash', 'femslash', 'mixed', 'other', 'article');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status ENUM('finished', 'in-progress', 'frozen');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating ENUM('0+', '6+', '12+', '16+', '18+', '21+');
CREATE INDEX IF NOT EXISTS item_by_facet_direction ON item(facet_direction);
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
