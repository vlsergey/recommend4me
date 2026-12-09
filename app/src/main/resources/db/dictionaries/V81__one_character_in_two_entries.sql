-- One character in two entries of a catalogue (#158; owner, 2026-12-09): a hero and the person behind the mask, a
-- pseudonym and its bearer, said the same by the catalogue. What the catalogue said of each entry as its universe was
-- read: the one entry of the universe it is the same as, one to one (same_as), and how much it is the real name
-- (real_name); the entry it is merged into, as the rule or the user's word decides (main_id), none of the main one.
ALTER TABLE universe_character ADD COLUMN same_as VARCHAR(100);
ALTER TABLE universe_character ADD COLUMN real_name INTEGER DEFAULT 0 NOT NULL;
ALTER TABLE universe_character ADD COLUMN main_id VARCHAR(100);
-- The entries merged into a character, found by its key
CREATE INDEX universe_character_main ON universe_character(catalogue, main_id);
-- The user's word on a pair: the entry this one is (its own id, a main one; the other's, merged into it); a word on the
-- pair alone says nothing of whether the entry is kept
ALTER TABLE universe_character_choice ALTER COLUMN included SET NULL;
ALTER TABLE universe_character_choice ADD COLUMN main_id VARCHAR(100);
-- Every entry asked of its catalogue again after the start, as of other languages: what each says of its characters'
-- other entries is read then
UPDATE universe SET languages = NULL;
