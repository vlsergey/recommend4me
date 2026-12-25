-- The statistics of a work and membership in an author or series change independently.
-- Keep the existing completion dates. A group already waiting for a membership change stays due.
DROP INDEX normalized_author_manner_waits;
ALTER TABLE normalized_author DROP COLUMN manner_waits;
ALTER TABLE normalized_author ADD COLUMN work_words_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_author ADD COLUMN manner_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
    CASE WHEN manner_at IS NULL OR manner_at < works_at OR manner_at < work_words_at
         THEN GREATEST(works_at, work_words_at) IGNORE NULLS END);
CREATE INDEX normalized_author_manner_waits ON normalized_author(manner_waits);

DROP INDEX normalized_series_manner_waits;
ALTER TABLE normalized_series DROP COLUMN manner_waits;
ALTER TABLE normalized_series ADD COLUMN work_words_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_series ADD COLUMN manner_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
    CASE WHEN manner_at IS NULL OR manner_at < works_at OR manner_at < work_words_at
         THEN GREATEST(works_at, work_words_at) IGNORE NULLS END);
CREATE INDEX normalized_series_manner_waits ON normalized_series(content_type, manner_waits);
