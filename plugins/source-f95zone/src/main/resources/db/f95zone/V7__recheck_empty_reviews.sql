-- The old reader reported the game as touched even when the list contained no reviews.
UPDATE captured_page SET read_at = NULL, content_keys = ARRAY[]
WHERE read_at IS NOT NULL AND content_keys IS NULL
  AND (url LIKE '%/reviews/%' OR url LIKE '%/br-reviews/%');
