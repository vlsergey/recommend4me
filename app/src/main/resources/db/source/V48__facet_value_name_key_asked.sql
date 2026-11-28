-- Every value's name keyed (V47): the key asked of every one from now on, and found by its index.
ALTER TABLE facet_value ALTER COLUMN name_key SET NOT NULL;
CREATE INDEX facet_value_name_key ON facet_value(facet, name_key);
