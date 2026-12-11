-- version 4
-- WHAT AFF'S MIGRATIONS (db/aff) LEAVE on the application's schema of a source's file: a new file made so at
-- once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of older files
-- never run on it. A new migration of db/aff changes this file too.

-- The categories of the archives' trees and their pages: a category is "index.php?cat=<cat>" of its archive
CREATE TABLE aff_category (
    archive VARCHAR(50) NOT NULL,
    name VARCHAR(500) NOT NULL,
    cat INT NOT NULL,
    PRIMARY KEY (archive, name, cat)
);

-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_pairings_line CHARACTER VARYING;

-- The facets AFF gives a work one value of at most — its status — in columns of the item's row
-- (item/ItemFacetColumns.kt, SingleFacets.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status ENUM('finished', 'in-progress', 'frozen');
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating ENUM('SFW', 'Adult', 'Adult +', 'Adult ++');
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
