-- The documents of the search by words are written of a site's item by a work of its source, by the dates of the
-- item's own row, no longer by a stage of the index of the list (owner, 2026-12-16: "the updating of the full-text index
-- should not depend on the index of the list", "split by the sites, as the fields of the works by the models"): when
-- the work last wrote the item's document, as its data were read, and when the values its work is given by the user's
-- word and the dictionaries last changed (asked anew of the list and the search alike). What waits - the item's
-- texts, other data, chapters or values dated after its document was written - is the date of that data in a column
-- computed of them, its index taking the items by it; an item never written is taken by the date its index of the
-- search was made, its date null.
-- The index of the search as kept was brought to every item by the stage over the works it replaces: every item there
-- is now taken as written by it, at the moment of the migration (the default filling the rows, then taken away).
-- One statement, the table copied once: of ficbook 1.4 million items
ALTER TABLE item ADD COLUMN (
    values_at TIMESTAMP WITH TIME ZONE,
    search_indexed_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    search_indexing_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN search_indexed_at < GREATEST(text_fields_at, data_at, chapters_at, values_at) IGNORE NULLS
            THEN GREATEST(text_fields_at, data_at, chapters_at, values_at) IGNORE NULLS END)
);
ALTER TABLE item ALTER COLUMN search_indexed_at DROP DEFAULT;
CREATE INDEX item_search_indexing_waits ON item(search_indexing_waits);
CREATE INDEX item_search_indexed_at ON item(search_indexed_at);
