-- WHO ANSWERED, AND THE MARKS OF A CHARACTER (docs/tagging.md, section 2a; owner, 2026-12-09: "Делай").

-- Who gave an answer on a work's value: none - the owner; else the AI agent that answered, by its name
-- ("ai-notes/<model>"). An agent changes only the answers of agents; the owner's word on an agent's answer makes it the
-- owner's
ALTER TABLE work_facet_correction ADD COLUMN said_by VARCHAR(100);

-- The marks of a character answered on a work: how it is in this work - its sex, its omegaverse role, its age, its
-- being -, each a normative tag of the group "characters", kept beside the answer that the work has the character, with
-- who set it (none - the owner). Nothing deletes them by itself: an answer is not taken back, nor a tag deleted, while
-- a mark stands on it
CREATE TABLE work_character_mark (
    work      BIGINT                   NOT NULL,
    facet     VARCHAR(100)             NOT NULL,
    value_key VARCHAR(500)             NOT NULL,
    tag       BIGINT                   NOT NULL,
    said_by   VARCHAR(100),
    marked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (work, facet, value_key, tag),
    CONSTRAINT work_character_mark_answer FOREIGN KEY (work, facet, value_key)
        REFERENCES work_facet_correction (work, facet, value_key),
    CONSTRAINT work_character_mark_tag FOREIGN KEY (tag) REFERENCES normalized_tag (id)
);
CREATE INDEX work_character_mark_of_tag ON work_character_mark (tag);
