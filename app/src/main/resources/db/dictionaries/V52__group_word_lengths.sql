-- How long the words of a normalized author's works and of a normalized series' works are (owner, 2026-12-02: "add to
-- the manner the distribution of the lengths of the words from 1 to 20 letters, normalized to 255"; "and 4 bytes the
-- number of the words counted"; "not the number of the words, but the number 255 stands for"): the lengths of their
-- top (manner.WordLengths, as packed), kept apart from the top - what the model of the words to a character reads of
-- every author, 24 bytes each, not every author's top. Written with the top; none till it is made with them
-- (manner.MannerGroups).
ALTER TABLE normalized_author ADD COLUMN word_lengths VARBINARY(24);
ALTER TABLE normalized_series ADD COLUMN word_lengths VARBINARY(24);
