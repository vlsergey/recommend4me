-- The pictures downloaded and not analysed yet, found by their originals on disk (owner, 2026-12-15: "task arguments
-- are not allowed"): the analysis of a source's pictures takes them by this condition of their own rows, no longer by
-- the works the queue kept waiting.
CREATE INDEX picture_downloaded ON picture(full_file);
