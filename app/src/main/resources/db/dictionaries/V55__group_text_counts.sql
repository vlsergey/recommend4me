-- What the texts of a normalized author's works and of a normalized series' works are made of, in place of how long
-- their words are (owner, 2026-12-02: "measure the share of the line breaks, the spaces and the punctuation in the text,
-- and put it in the manners"; "replace the histogram with the counters"): of their tops, the words and the characters
-- by their classes summed (manner.TextCounts, as packed), kept apart from the top - what the model of the words to a
-- character reads of every author, 56 bytes each, not every author's top. Written with the top; none till it is made
-- with them (manner.MannerGroups).
ALTER TABLE normalized_author DROP COLUMN word_lengths;
ALTER TABLE normalized_author ADD COLUMN text_counts VARBINARY(56);
ALTER TABLE normalized_series DROP COLUMN word_lengths;
ALTER TABLE normalized_series ADD COLUMN text_counts VARBINARY(56);
