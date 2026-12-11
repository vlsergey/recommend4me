-- version 1
-- WHAT THE MIGRATIONS OF THE TESTS' SITES (db/test-sites) LEAVE on the application's schema of a source's file: a new
-- file made so at once (Database.pluginsMade). A new migration of db/test-sites changes this file too, and
-- SourceSchemaTest compares the two.
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_annotation CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_pairings CHARACTER VARYING;
