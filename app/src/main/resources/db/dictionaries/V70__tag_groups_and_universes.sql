-- THE GROUPS OF THE TAGS AND THE UNIVERSE A TAG IS OF (docs/tagging.md, section 2; owner, 2026-12-09).

-- The groups, one list for the whole application: their order shown and whether a work not graded shows their tags
-- behind an eye. Their names are words of the interface, by the key: never kept here
CREATE TABLE tag_group (
    "KEY"    VARCHAR(50) NOT NULL PRIMARY KEY,
    position INT         NOT NULL,
    spoiler  BOOLEAN     NOT NULL
);
INSERT INTO tag_group ("KEY", position, spoiler) VALUES
    ('direction', 1, FALSE),
    ('genre', 2, FALSE),
    ('tone', 3, FALSE),
    ('canon-relation', 4, FALSE),
    ('narration', 5, FALSE),
    ('place', 6, FALSE),
    ('time', 7, FALSE),
    ('characters', 8, FALSE),
    ('relationships', 9, FALSE),
    ('premises', 10, FALSE),
    ('themes', 11, FALSE),
    ('canon-events', 12, TRUE),
    ('character-deviations', 13, FALSE),
    ('universe-deviations', 14, FALSE),
    ('harm', 15, TRUE),
    ('ending', 16, TRUE),
    ('sex', 17, FALSE),
    ('game', 18, FALSE),
    ('service', 19, FALSE),
    ('misc', 20, FALSE);

-- The group of a tag, every one in "misc" till it is sorted; a group with tags is not deleted
ALTER TABLE normalized_tag ADD COLUMN tag_group VARCHAR(50) DEFAULT 'misc' NOT NULL;
CREATE INDEX normalized_tag_group ON normalized_tag (tag_group);
ALTER TABLE normalized_tag ADD CONSTRAINT normalized_tag_group_key FOREIGN KEY (tag_group) REFERENCES tag_group ("KEY");

-- The one universe a tag is of, none of a general tag: offered to the works of that universe alone; a universe with
-- tags is not deleted, universes merged move their tags to the one kept
ALTER TABLE normalized_tag ADD COLUMN fandom BIGINT;
CREATE INDEX normalized_tag_fandom ON normalized_tag (fandom);
ALTER TABLE normalized_tag ADD CONSTRAINT normalized_tag_fandom_key FOREIGN KEY (fandom) REFERENCES fandom (id);
