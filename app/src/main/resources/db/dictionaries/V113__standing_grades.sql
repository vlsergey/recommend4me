-- A release no longer withdraws the user's grade. Preserve older grades for history and training.
ALTER TABLE work_rating ADD COLUMN in_effect BOOLEAN DEFAULT TRUE NOT NULL;
UPDATE work_rating SET in_effect = FALSE
WHERE (work, source, item, version) IN (
    SELECT work, source, item, version FROM (
        SELECT work, source, item, version,
               ROW_NUMBER() OVER (PARTITION BY work ORDER BY rated_at DESC, source, item, version) AS pos
        FROM work_rating
    ) WHERE pos > 1
);

-- Populate the new nullable date in the list index through the normal queue, for rated works only.
-- Some early ratings predate the work change journal. Its waiting column needs a non-null date.
UPDATE normalized_work SET listed_at = NULL, changed_at = COALESCE(changed_at, CURRENT_TIMESTAMP)
WHERE id IN (SELECT work FROM work_rating);
