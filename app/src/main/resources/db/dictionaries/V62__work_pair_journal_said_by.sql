-- Who said a word on a pair when it was not the user by hand: the model that marked it (owner, 2026-12-03: "in the journal
-- it is to be marked that it was marked not by hand but by the model"); none - the user
ALTER TABLE work_pair_journal ADD COLUMN said_by VARCHAR(100);
