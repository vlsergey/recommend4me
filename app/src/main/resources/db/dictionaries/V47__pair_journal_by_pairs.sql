-- The words on a pair of items found by the pair: a page of the journal tells which of its words are the newest on
-- their pairs by the words on those pairs alone, not by every word of the journal (2026-11-28)
CREATE INDEX work_pair_journal_pair ON work_pair_journal(source, item, other_source, other_item);
