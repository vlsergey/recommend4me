-- version 9
-- WHAT FICBOOK'S MIGRATIONS (db/ficbook) LEAVE on the application's schema of a source's file: a new file made so at
-- once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of older files
-- never run on it (2026-12-05: V4 and V5 read the HTML of the kept pages from the column V62 of the application's
-- migrations dropped, and failed every new file of ficbook). A new migration of db/ficbook changes this file too.

-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_notes CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_dedication CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_pairings_line CHARACTER VARYING;

-- The facets ficbook gives a work one value of at most — its direction, age rating and status — in columns of the
-- item's row (item/ItemFacetColumns.kt, SingleFacets.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_direction ENUM('gen', 'het', 'slash', 'femslash', 'mixed', 'other', 'article');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_age_rating_site ENUM('g', 'pg-13', 'r', 'nc-17', 'nc-21');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status ENUM('finished', 'in-progress', 'frozen');
CREATE INDEX IF NOT EXISTS item_by_facet_direction ON item(facet_direction);
CREATE INDEX IF NOT EXISTS item_by_facet_age_rating_site ON item(facet_age_rating_site);
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
