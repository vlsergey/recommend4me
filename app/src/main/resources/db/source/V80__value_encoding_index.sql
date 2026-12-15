-- The names and the descriptions of a facet waiting to be encoded, the one waiting longest first, as V79 dated them;
-- the order of them by their changes, which the encoding went by before, goes.
CREATE INDEX facet_value_name_encoding ON facet_value(facet, name_encoding_waits);
DROP INDEX facet_value_changed;
CREATE INDEX facet_value_description_encoding ON facet_value_description(facet, encoding_waits);
DROP INDEX facet_value_description_changed;
