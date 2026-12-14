-- THE NORMALIZED CHARACTERS OF EVERY NORMALIZED UNIVERSE AND EVERY NAME EACH GOES BY (owner, 2026-12-14: "the model
-- knows nothing of the catalogue; it knows the normalized characters; they are prepared already"): what the models read
-- of the characters, one table of the universes' characters by the universe and one column of every name of a
-- character. Every character of a universe whose characters are read has its row, one the user's word or its classes
-- leave out marked ignored — kept, not deleted, so a choice changed makes nothing anew (owner). Made of the catalogues'
-- entries as they change, at once (UniverseCast); the universes of no row yet made so after the start.
ALTER TABLE normalized_character ADD COLUMN names CHARACTER VARYING(1000) ARRAY;

CREATE TABLE normalized_character_universe (
    universe BIGINT NOT NULL,
    character BIGINT NOT NULL,
    ignored BOOLEAN NOT NULL,
    PRIMARY KEY (universe, character),
    FOREIGN KEY (universe) REFERENCES fandom (id),
    FOREIGN KEY (character) REFERENCES normalized_character (id)
);

CREATE INDEX normalized_character_universe_of ON normalized_character_universe (character);
