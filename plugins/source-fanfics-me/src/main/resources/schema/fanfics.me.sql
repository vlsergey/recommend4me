-- WHAT FANFICS.ME'S MIGRATIONS (db/fanfics.me) LEAVE on the application's schema of a source's file: a new file made so at
-- once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of older files
-- never run on it. A new migration of db/fanfics.me changes this file too.

-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_notes CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_pairings_line CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_original_title CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_original_link CHARACTER VARYING;
