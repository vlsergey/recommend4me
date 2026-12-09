-- The top of a normalized author's and of a normalized series' works is no more kept with a hash of what it was summed
-- of (owner, 2026-12-09: "whether anything is to be updated is to be tracked by dates"): it is made anew of the groups
-- whose works' tops or lists of works changed, as their dates tell, and written where it comes out other than it was.
ALTER TABLE normalized_author DROP COLUMN word_top_made;
ALTER TABLE normalized_series DROP COLUMN word_top_made;
