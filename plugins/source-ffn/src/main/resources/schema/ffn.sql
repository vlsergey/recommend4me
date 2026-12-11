-- version 6
-- WHAT FANFICTION.NET'S MIGRATIONS (db/ffn) LEAVE on the application's schema of a source's file: a new file made so
-- at once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of older files
-- never run on it. A new migration of db/ffn changes this file too, and SourceSchemaTest compares the two.

-- The site's fandoms by their names, each with the path of its page
CREATE TABLE ffn_fandom (
    name VARCHAR(500) NOT NULL,
    path VARCHAR(500) NOT NULL,
    PRIMARY KEY (name, path)
);

-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_pairings_line CHARACTER VARYING;

-- The facets the site gives a work one value of at most — its status and its rating in the site's own words — in
-- columns of the item's row (item/ItemFacetColumns.kt, SingleFacets.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status ENUM('finished', 'in-progress', 'frozen');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating ENUM('K', 'K+', 'T', 'M');
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
