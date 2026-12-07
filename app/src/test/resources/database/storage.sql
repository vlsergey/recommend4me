-- A file of DuckDB a test of the copying of a file of an older storage version makes (database.DuckStorage): a table of
-- an index, as the index of the list has, whose rows deleted a file of an older version keeps
CREATE TABLE item_vector (
    item_key VARCHAR NOT NULL,
    vec BLOB NOT NULL
);
CREATE INDEX item_vector_key ON item_vector (item_key);
