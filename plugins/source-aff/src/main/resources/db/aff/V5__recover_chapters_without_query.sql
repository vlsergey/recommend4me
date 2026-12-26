-- On upgrades from before source V94 the current parser has already described these pages offline.
-- An older live parser without a work number in the URL could not have stored their texts.
UPDATE captured_page SET read_at = NULL, content_keys = ARRAY[]
WHERE read_at IS NOT NULL AND item_id IS NULL AND url LIKE '%/story.php';
