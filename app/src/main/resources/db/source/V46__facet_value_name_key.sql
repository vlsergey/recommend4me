-- The key of every value's name (NameKey: in lower case, its punctuation spaces, its spaces single, none at its ends),
-- found by its index: a site's tag or fandom seen first is bound to the normalized one of its name by the keys alone
-- (owner, 2026-11-28). Filled by V47, asked of every value by V48.
ALTER TABLE facet_value ADD COLUMN name_key VARCHAR(1000);
