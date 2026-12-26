-- V94 uses the installed parser, even on upgrades from a version that never read these layouts.
-- A reader or compact shelf that did not supply any item still needs a live reading.
UPDATE captured_page SET read_at = NULL, content_keys = ARRAY[]
WHERE read_at IS NOT NULL AND item_id IS NULL
  AND (url LIKE 'https://author.today/reader/%' OR CAST(content_keys AS VARCHAR) LIKE '%x:card:%');
