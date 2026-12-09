-- A TAG IS OF SEVERAL UNIVERSES, EACH SAID BY SOMEONE (owner, 2026-12-09: "the normative tags may be of different
-- universes too, many to many; such a link has a mark of who set it: some site, or by hand"). A link said by hand is
-- kept here; one said by a site is read of what the site says, never copied: its tag's fandoms on the site
-- (site_tag_fandom), each bound to a universe (fandom_site), of the site's tags bound to the tag (site_tag).

-- The site's own fandoms of its tag, as the site says them - AO3's page of a tag lists them among its "Parent tags"
-- (owner, 2026-12-09) -, by the site's keys: kept whether the tag and the fandoms are bound or not yet
CREATE TABLE site_tag_fandom (
    source  VARCHAR(100)             NOT NULL,
    tag     VARCHAR(500)             NOT NULL,
    fandom  VARCHAR(500)             NOT NULL,
    said_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (source, tag, fandom)
);
CREATE INDEX site_tag_fandom_of ON site_tag_fandom (source, fandom);

-- The universes a tag is bound to by hand, each its own row, with who bound it: none - the owner; else the AI agent, by
-- its name ("ai-notes/<model>"). An agent changes only the links of agents; the owner's word on one makes it the
-- owner's. A universe with tags is not deleted, a tag neither: merged, their links go with them
CREATE TABLE normalized_tag_universe (
    tag      BIGINT                   NOT NULL,
    universe BIGINT                   NOT NULL,
    said_by  VARCHAR(100),
    said_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (tag, universe),
    CONSTRAINT normalized_tag_universe_tag FOREIGN KEY (tag) REFERENCES normalized_tag (id),
    CONSTRAINT normalized_tag_universe_of FOREIGN KEY (universe) REFERENCES fandom (id)
);
CREATE INDEX normalized_tag_universe_universe ON normalized_tag_universe (universe);

-- The one universe a tag was of, said by hand - who said it was not kept: the owner's -: its link now
INSERT INTO normalized_tag_universe (tag, universe, said_at)
SELECT id, fandom, CURRENT_TIMESTAMP FROM normalized_tag WHERE fandom IS NOT NULL;
ALTER TABLE normalized_tag DROP CONSTRAINT normalized_tag_fandom_key;
DROP INDEX IF EXISTS normalized_tag_fandom;
ALTER TABLE normalized_tag DROP COLUMN fandom;
