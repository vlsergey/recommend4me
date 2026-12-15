-- The pieces of the tags' names are kept no more (owner, 2026-12-15: no index larger than the text it indexes; the
-- pieces made when a place is asked for): the tags by a work's text read the pieces of the names of the tags they hold
-- against its windows as they are asked. Their rows, of the model of a projection of the pieces, go.
DELETE FROM tag_vector WHERE model LIKE 'pieces:%';
