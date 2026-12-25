-- AO3 uses "No Fandom" on its general tags. Only site assertions about tags change.
-- Keep fandoms of works, manual universe assignments and every other source intact.
MERGE INTO dictionary_date (dictionary, changed_at) KEY (dictionary)
SELECT 'tags:books', CURRENT_TIMESTAMP
WHERE EXISTS (SELECT 1 FROM site_tag_fandom WHERE source = 'ao3' AND LOWER(fandom) = 'no fandom');

DELETE FROM site_tag_fandom WHERE source = 'ao3' AND LOWER(fandom) = 'no fandom';
