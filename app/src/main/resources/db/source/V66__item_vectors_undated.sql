-- The date an item's vectors last changed (V63) dropped: it told whether a document of the index of the list held the
-- vectors its source keeps, and the index holds no vector of a text any more (owner, 2026-12-07: the search of the
-- duplicates compares the descriptions by their letters alone, erring no more without their meaning).
ALTER TABLE item DROP COLUMN vectors_at;
