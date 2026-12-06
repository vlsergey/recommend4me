-- Who said a word on two authors when it was not the user by hand: the model that marked them (owner, 2026-12-06: "yes,
-- add the mark for the authors", as the journal of the works' pairs has it, V62); none - the user. Of two authors told
-- apart or partly one, on their pair; of two merged, on every author of a site the merge brought.
ALTER TABLE normalized_author_distinct ADD COLUMN said_by VARCHAR(100);
ALTER TABLE site_author ADD COLUMN said_by VARCHAR(100);
