-- The mark of interest of a work is one of three levels, the middle neutral (owner, 2026-12-14: "instead of two marks
-- make three, the middle neutral"): 1 - not interesting, 2 - neutral, 3 - interesting. A work marked interesting was
-- of the highest, one marked not of the lowest.
ALTER TABLE work_interest ADD COLUMN level SMALLINT;
UPDATE work_interest SET level = CASE WHEN interesting THEN 3 ELSE 1 END;
ALTER TABLE work_interest ALTER COLUMN level SET NOT NULL;
ALTER TABLE work_interest DROP COLUMN interesting;
