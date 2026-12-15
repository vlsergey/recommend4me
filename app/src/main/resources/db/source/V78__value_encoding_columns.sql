-- A value's name and its description keep when they were encoded (owner, 2026-12-15: "there must be no tasks of
-- several anchors; make it dates by the model of the data too"), and wait since their change after it, those of no
-- date (written before the dates were kept, V71) as of the first of all: dated as the encoding of before had done them
-- by V79, the indexes of the waiting made by V80, once they are.
ALTER TABLE facet_value ADD COLUMN name_encoded_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value ADD COLUMN name_encoding_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN
    name_encoded_at IS NULL THEN COALESCE(changed_at, TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00+00') WHEN
    name_encoded_at < changed_at THEN changed_at END);
ALTER TABLE facet_value_description ADD COLUMN encoded_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_value_description ADD COLUMN encoding_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN
    encoded_at IS NULL THEN COALESCE(changed_at, TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00+00') WHEN
    encoded_at < changed_at THEN changed_at END);
