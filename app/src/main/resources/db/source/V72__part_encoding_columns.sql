-- The chapters dated (owner, 2026-12-15: "add the columns of the time a chapter was updated and the time it was
-- vectorized"): when the text of a part last changed, set by the write that changes it, and when its vectors were
-- written of its text, as it was read for them. What waits to be encoded - a text kept, on the site, encoded never or
-- before it last changed - is the date of its change in a column computed of these, its index taking the parts by it
-- (V74). The parts kept are dated by V73.
ALTER TABLE part ADD COLUMN (
    text_changed_at TIMESTAMP WITH TIME ZONE,
    encoded_at TIMESTAMP WITH TIME ZONE,
    encoding_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN content_hash IS NOT NULL AND taken_off_at IS NULL
            AND (encoded_at IS NULL OR encoded_at < text_changed_at) THEN text_changed_at END)
);
