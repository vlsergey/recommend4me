-- The model of the words to a character learns of a work's site, its languages, its tags and what its authors' other
-- texts are made of, no author's id nor the lengths of their words (owner, 2026-12-02: "remove the authors, replace the
-- histogram with the counters"; the tags back): the model kept, of the authors' steps and of the lengths', is let go,
-- and fitted again as the application starts (WordsPerCharFitting.started)
DELETE FROM work_size_model;
