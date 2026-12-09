-- A score of the reranker is kept with when it was read (read_at), not with a hash of the texts it read (owner,
-- 2026-12-09: "whether anything is to be updated is to be told by dates"): a score is the work's as it is while its
-- document of the search was written into the index no later than the score was read. The scores kept before, of no
-- such date, are gone: a line searched again reads its works anew.
DELETE FROM search_score;
ALTER TABLE search_score DROP COLUMN texts_hash;
ALTER TABLE search_score ADD COLUMN read_at TIMESTAMP WITH TIME ZONE NOT NULL;
