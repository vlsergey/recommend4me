-- version 4
-- WHAT AUTHOR.TODAY'S MIGRATIONS (db/author.today) LEAVE on the application's schema of a source's file: a new file
-- made so at once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of
-- older files never run on it. A new migration of db/author.today changes this file too, and SourceSchemaTest compares
-- the two.

-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_notes CHARACTER VARYING;

-- The facets the site gives a work one value of at most — its status, whether it is for adults, paid and bought — in
-- columns of the item's row (item/ItemFacetColumns.kt, SingleFacets.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_status CHARACTER VARYING(500);
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_adult BOOLEAN;
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_paid BOOLEAN;
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_bought BOOLEAN;
CREATE INDEX IF NOT EXISTS item_by_facet_status ON item(facet_status);
CREATE INDEX IF NOT EXISTS item_by_facet_adult ON item(facet_adult);
CREATE INDEX IF NOT EXISTS item_by_facet_paid ON item(facet_paid);
CREATE INDEX IF NOT EXISTS item_by_facet_bought ON item(facet_bought);
