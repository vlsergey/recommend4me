-- A kept page is kept with when its source read it, not with the version of the way of reading it was read by (owner,
-- 2026-12-09: "whether anything is to be updated is to be tracked by dates"; "no versions there"): it is read again when
-- it is unread - its source failed on it, or it was marked so by a query as its source came to read its pages otherwise.
-- A page read before is taken for read as it came; one its source failed on (version 0) stays unread.
ALTER TABLE captured_page ADD COLUMN read_at TIMESTAMP WITH TIME ZONE;
UPDATE captured_page SET read_at = captured_at WHERE parser_version <> 0;
DROP INDEX captured_page_by_parser;
ALTER TABLE captured_page DROP COLUMN parser_version;
CREATE INDEX captured_page_unread ON captured_page(read_at);
