-- Where a run of a work over the works began and where it stopped (owner, 2026-12-10): a row of the history of the
-- background works tells the place it went on from and the place it left for the next run, so a sweep that never
-- reaches the works it was planned for is seen. Of the runs kept, none: they say nothing of their places.
ALTER TABLE task_run ADD COLUMN from_grade DOUBLE PRECISION;
ALTER TABLE task_run ADD COLUMN from_work CHARACTER VARYING(1000);
ALTER TABLE task_run ADD COLUMN went_on BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE task_run ADD COLUMN to_grade DOUBLE PRECISION;
ALTER TABLE task_run ADD COLUMN to_work CHARACTER VARYING(1000);
