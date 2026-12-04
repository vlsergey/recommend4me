-- The comparisons of the page of the models kept (#75; owner, 2026-12-04: "keep them in the database of the models"):
-- of every kind of comparison and of what it compares - a type's scorers of the grades or of interest, its methods of
-- the pairs of works or of authors, a field of a site, the ways of reading the sites' fandoms - the last one started,
-- as the page shows it (JSON of the API), written as it goes; it outlives a restart, which no longer forgets it
CREATE TABLE comparison (
    kind VARCHAR NOT NULL,
    of_what VARCHAR NOT NULL,
    shown CHARACTER LARGE OBJECT NOT NULL,
    PRIMARY KEY (kind, of_what)
);
