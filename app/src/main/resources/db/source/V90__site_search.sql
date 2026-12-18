-- A site's fields and its chapters are separate documents. The old mixed document dates neither.
-- Lucene's new format requires every existing item once, including chapters imported before chapters_at.
ALTER TABLE item DROP COLUMN search_indexing_waits, search_indexed_at, values_at;
ALTER TABLE item ADD COLUMN (
    site_indexed_at TIMESTAMP WITH TIME ZONE,
    chapter_indexed_at TIMESTAMP WITH TIME ZONE DEFAULT TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00+00',
    site_indexing_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN site_indexed_at < GREATEST(text_fields_at, data_at) IGNORE NULLS
            THEN GREATEST(text_fields_at, data_at) IGNORE NULLS END),
    chapter_indexing_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN chapter_indexed_at IS NULL OR chapter_indexed_at < chapters_at THEN chapters_at END)
);
ALTER TABLE item ALTER COLUMN chapter_indexed_at DROP DEFAULT;
CREATE INDEX item_site_indexing_waits ON item(site_indexing_waits);
CREATE INDEX item_site_indexed_at ON item(site_indexed_at);
CREATE INDEX item_chapter_indexing_waits ON item(chapter_indexing_waits);
CREATE INDEX item_chapter_indexed_at ON item(chapter_indexed_at);
