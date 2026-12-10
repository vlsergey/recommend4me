-- A CHARACTER MERGED INTO ANOTHER, BOTH KEPT (owner, 2026-12-10: "the absorbed character keeps its own answers, but
-- goes to the training of the models with the number of the main one"): the main character it is merged into, none of
-- a character of its own. Its number, its entries and the answers given on it stay its own; whatever reads the works'
-- characters for the models, the card and the list reads it as its main one; the relation taken back, it is what it
-- was. Never a chain: a main character is merged into none. The key refuses the delete of a main character: what is
-- merged into it is parted first, by the code that deletes it
ALTER TABLE normalized_character ADD COLUMN merged_into BIGINT;
ALTER TABLE normalized_character ADD CONSTRAINT normalized_character_merged_into
    FOREIGN KEY (merged_into) REFERENCES normalized_character (id);
-- The characters merged into one, found by its number
CREATE INDEX normalized_character_merged ON normalized_character (merged_into);
