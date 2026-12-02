-- The vectors of the paragraphs go (2026-12-02: "remove the paragraphs' vectors, replace the tags by the text by the
-- search by meaning"): the tags by a work's own text are held against the vectors of its chapters' windows, those the
-- search by meaning reads, and the second run of the encoder over every chapter - 39 s of the 72 of a turn of 50 works -
-- is made no more. What the part said of them goes; their column family of the store of the parts is dropped by the
-- store as it opens (PartStore.FORMER)
ALTER TABLE part DROP COLUMN paragraphs_hash, paragraphs_encoder;
