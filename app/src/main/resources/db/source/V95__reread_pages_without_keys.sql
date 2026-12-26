-- Only the missing keys of a previously successful parse warrant recovery. Leave failed attempts unread.
-- An empty array while unread distinguishes recovery from a first attempt. Never use it as coverage.
UPDATE captured_page SET read_at = NULL, content_keys = ARRAY[]
WHERE read_at IS NOT NULL AND content_keys IS NULL;
