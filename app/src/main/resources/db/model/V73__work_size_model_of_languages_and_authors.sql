-- The model of the words to a character learns of a work's site, its languages and its normalized authors alone, no
-- tag (owner, 2026-12-02: "take only the language and the authors; the tags thrown out of the model"): the model kept,
-- of the tags' steps and of a penalty of four kinds of features, is let go, and fitted again as the application starts
-- (WordsPerCharFitting.started)
DELETE FROM work_size_model;
