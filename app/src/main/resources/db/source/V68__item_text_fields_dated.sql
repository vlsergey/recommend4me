-- The date an item's title or a text of its own last changed, apart from the date of the rest of what the site says of
-- it (`data_at`; owner, 2026-12-14: "split the date into the date of the text fields and the date of the other fields"):
-- what the vectors of its texts are encoded by. Filled of the items there are by V69.
ALTER TABLE item ADD COLUMN text_fields_at TIMESTAMP WITH TIME ZONE;
