-- The codes of the pieces of the chapters and of the texts are kept no more (owner, 2026-12-15: no index larger than
-- the text it indexes - the pieces of ficbook's chapters alone would take five times its text): the place of a line in
-- a work shown is found of the pieces of the windows around the one found, made when it is asked for. Gone with them
-- the key of the projection they were made by, of a chapter and of a text; their codes go with their family of the
-- store of the parts as it opens.
DROP INDEX text_vector_kept;
ALTER TABLE text_vector DROP COLUMN pieces;
CREATE INDEX text_vector_kept ON text_vector(item_id, text_key, encoder, text_hash, full_text);
ALTER TABLE part DROP COLUMN pieces;
