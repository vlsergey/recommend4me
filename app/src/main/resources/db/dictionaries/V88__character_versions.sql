-- A version of a character — of a film or a series, based on the one of the original work — is that character (owner,
-- 2026-12-10): what the catalogue said of each entry as its universe was read, the entries it is a version of, by
-- commas (version_of); the one of them that is a character of the same universe of the dictionary, as decided after
-- every reading of the universe and every binding of its entries (original_id), the entry merged into it unless the user
-- parted them (main_id).
ALTER TABLE universe_character ADD COLUMN version_of VARCHAR(1000);
ALTER TABLE universe_character ADD COLUMN original_id VARCHAR(100);
-- The user's word on a version: its original, one character; its own id, two
ALTER TABLE universe_character_choice ADD COLUMN original_id VARCHAR(100);
-- Every entry asked of its catalogue again after the start, as of other languages: what each says its characters are
-- versions of is read then, the versions the catalogue's plugin left out before among its entries now
UPDATE universe SET languages = NULL;
