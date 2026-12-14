-- A task over the works keeps no place it goes on from (owner, 2026-12-14: "every round updates all the works in
-- practically the same order; and above all a restart goes on from the works of the oldest date, not from those done
-- lately"): a sweep takes the works its stage did longest ago first, those it did marked so in the index of the list,
-- so nothing of where it stands is kept but what it did. The places a run went on from and stopped at go with it; a
-- run still tells whether it left the rest to the next.
ALTER TABLE queued_task DROP COLUMN cursor_grade;
ALTER TABLE queued_task DROP COLUMN cursor_work;
ALTER TABLE task_run DROP COLUMN from_grade;
ALTER TABLE task_run DROP COLUMN from_work;
ALTER TABLE task_run DROP COLUMN to_grade;
ALTER TABLE task_run DROP COLUMN to_work;
