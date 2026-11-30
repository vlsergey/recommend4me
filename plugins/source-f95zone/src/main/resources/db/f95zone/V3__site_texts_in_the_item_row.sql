-- A column of the item's row for every text the site gives its works, as the application reads them
-- (item/ItemTexts.kt, SiteTexts.columnOf): made by the application's own migration of the texts already
-- kept (V38), made here of a new file and of a text no work had yet.
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_overview CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_genre CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_notes CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_changelog_latest CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_changelog CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_attributes CHARACTER VARYING;
