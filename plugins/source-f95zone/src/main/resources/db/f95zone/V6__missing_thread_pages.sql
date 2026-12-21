-- Only an outstanding refusal for the current version. A 403 also covers browser checks.
-- The legacy table has no refusal date. Record when the existing state was observed.
INSERT INTO item_availability (item_id, reason, checked_at)
SELECT t.item_id, CASE t.refused_status WHEN 404 THEN 'NOT_FOUND' ELSE 'GONE' END, CURRENT_TIMESTAMP
FROM f95_thread t JOIN item i ON i.internal_id = t.item_id
WHERE t.refused_status IN (404, 410) AND t.refused_version = i.version
  AND NOT EXISTS (SELECT 1 FROM item_availability a WHERE a.item_id = t.item_id);

UPDATE f95_thread SET refused_version = NULL, refused_status = NULL WHERE refused_status IN (404, 410);
