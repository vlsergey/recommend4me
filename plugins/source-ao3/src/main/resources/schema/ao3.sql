-- version 6
-- WHAT AO3'S MIGRATIONS (db/ao3) LEAVE on the application's schema of a source's file: a new file made so at
-- once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of older files
-- never run on it. A new migration of db/ao3 changes this file too.

-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_notes CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_pairings_line CHARACTER VARYING;

-- The facets AO3 gives a work one value of at most — its rating in the archive's own word and its status — in columns
-- of the item's row (item/ItemFacetColumns.kt, SingleFacets.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status ENUM('finished', 'in-progress', 'frozen');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating
    ENUM('Not Rated', 'General Audiences', 'Teen And Up Audiences', 'Mature', 'Explicit');
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
