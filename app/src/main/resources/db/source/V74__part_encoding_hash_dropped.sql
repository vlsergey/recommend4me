-- The hash of the text a part's vectors were encoded of, and the encoder, go (owner, 2026-12-15: "then encoded_hash
-- and encoder go"): the dates of V72 tell what waits, the parts dated by V73. The parts are taken by what waits, the one
-- waiting longest first, and by when they were encoded, those encoded before the encoding of now was required first.
ALTER TABLE part DROP COLUMN encoded_hash, encoder;
ALTER TABLE part ALTER COLUMN text_changed_at SET NOT NULL;
CREATE INDEX part_encoding_waits ON part(encoding_waits);
CREATE INDEX part_encoded ON part(encoded_at);
