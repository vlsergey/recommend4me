-- The tags by a work's own text are held against the windows of its chapters, as the search by meaning reads them, the
-- vectors of the paragraphs gone (2026-12-02): an answer is on a passage — a window, by its number in its part and the
-- hash of its text — of the third cutting. The answers on the lines (1) and the paragraphs (2) stay, the user's word,
-- neither hiding a passage nor teaching the model any more: their closeness was to a passage of another size
ALTER TABLE tag_text_answer ALTER COLUMN paragraph_no RENAME TO passage;
ALTER TABLE tag_text_answer ALTER COLUMN paragraph_hash RENAME TO passage_hash;
