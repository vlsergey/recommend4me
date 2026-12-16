-- What is made of a site's item alone is made by the dates of the item's own row (owner, 2026-12-16: the vectors of the
-- text fields "should listen to the original events of the change of the sites' data", not to the index of the list):
-- of the vectors of its text fields, of the names of its cast and of the vectors of its sets, when the work last did
-- the item, as its data were read, and when what it made of the item last changed - what the stages over the works read
-- of it, brought into the index of the list as the item's other dates are. What waits - data dated after the work did
-- the item - is the date of that data in a column computed of these, its index taking the items by it; an item never
-- done is taken by the date the encoding is required after, its done date null.
-- One statement, the table copied once: of ficbook 1.4 million items
ALTER TABLE item ADD COLUMN (
    text_fields_encoded_at TIMESTAMP WITH TIME ZONE,
    cast_names_encoded_at TIMESTAMP WITH TIME ZONE,
    sets_made_at TIMESTAMP WITH TIME ZONE,
    text_field_vectors_at TIMESTAMP WITH TIME ZONE,
    cast_name_vectors_at TIMESTAMP WITH TIME ZONE,
    set_vectors_at TIMESTAMP WITH TIME ZONE,
    -- The texts dated apart since 2026-12-14: of an item written before, the date of its other fields
    text_fields_encoding_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN text_fields_encoded_at < COALESCE(text_fields_at, data_at) THEN COALESCE(text_fields_at, data_at) END),
    cast_names_encoding_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN cast_names_encoded_at < GREATEST(COALESCE(text_fields_at, data_at), COALESCE(data_at, text_fields_at))
            THEN GREATEST(COALESCE(text_fields_at, data_at), COALESCE(data_at, text_fields_at)) END),
    sets_making_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN sets_made_at < GREATEST(COALESCE(reviews_at, pictures_at), COALESCE(pictures_at, reviews_at))
            THEN GREATEST(COALESCE(reviews_at, pictures_at), COALESCE(pictures_at, reviews_at)) END)
);
CREATE INDEX item_text_fields_encoding_waits ON item(text_fields_encoding_waits);
CREATE INDEX item_cast_names_encoding_waits ON item(cast_names_encoding_waits);
CREATE INDEX item_sets_making_waits ON item(sets_making_waits);
CREATE INDEX item_text_fields_encoded_at ON item(text_fields_encoded_at);
CREATE INDEX item_cast_names_encoded_at ON item(cast_names_encoded_at);
CREATE INDEX item_sets_made_at ON item(sets_made_at);
