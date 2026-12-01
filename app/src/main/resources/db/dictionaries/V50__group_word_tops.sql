-- The top of the words of a normalized author's works and of a normalized series' works, a property of each (owner,
-- 2026-12-01: "the tops of the author and the series are kept in the database as properties of the normalized authors
-- and series"): the sum of the tops of its works' texts (manner.WordTop, as packed), and the hash of what it was summed
-- of - made again when its works, their texts or their languages change (manner.MannerGroups). None till made.
ALTER TABLE normalized_author ADD COLUMN word_top VARBINARY;
ALTER TABLE normalized_author ADD COLUMN word_top_made VARCHAR(64);
ALTER TABLE normalized_series ADD COLUMN word_top VARBINARY;
ALTER TABLE normalized_series ADD COLUMN word_top_made VARCHAR(64);
