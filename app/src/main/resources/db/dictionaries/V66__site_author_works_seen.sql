-- How many works the site gives its author of every role, as the author's page showed last (owner, 2026-12-05: "for
-- the author, remember how many works of theirs as an author, a co-author, a beta, a gamma we last saw in the menu"):
-- told against the works the source keeps of them; none of a role no page counted
ALTER TABLE site_author ADD COLUMN (
    works_seen      INTEGER,
    coauthored_seen INTEGER,
    beta_seen       INTEGER,
    gamma_seen      INTEGER
);
