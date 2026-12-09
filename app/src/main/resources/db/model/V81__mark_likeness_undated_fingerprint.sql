-- The likeness to the user's marks is made anew at every training, never kept by a fingerprint of the marks and the
-- words on their matches nor by how far the catalogue grew since (owner, 2026-12-09: "whether anything is to be updated
-- is to be tracked by dates"; a mark taken back leaves no date): what it was made of goes.
ALTER TABLE mark_likeness DROP COLUMN fingerprint;
ALTER TABLE mark_likeness DROP COLUMN items;
