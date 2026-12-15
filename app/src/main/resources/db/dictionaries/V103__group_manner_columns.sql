-- A normalized author and a normalized series keep when their manner was last made of their works (owner, 2026-12-15:
-- "there must be no tasks of several anchors; make it dates by the model of the data too"), and wait since the change
-- of their list of works after it: dated as the manners of before had made them by V104, the indexes of the waiting
-- made by V105, once they are.
ALTER TABLE normalized_author ADD COLUMN manner_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_author ADD COLUMN manner_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN manner_at
    IS NULL OR manner_at < works_at THEN works_at END);
ALTER TABLE normalized_series ADD COLUMN manner_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_series ADD COLUMN manner_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN manner_at
    IS NULL OR manner_at < works_at THEN works_at END);
