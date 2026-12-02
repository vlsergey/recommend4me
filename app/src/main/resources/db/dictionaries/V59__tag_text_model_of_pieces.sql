-- The tags by a work's text are found by the pieces of their names against the pieces of its chapters, not by the
-- windows (2026-12-02): the closeness is the mean of the best cosines of a name's pieces, of another scale. The model
-- of the closeness is let go, fitted again of the answers on the places of the pieces as they are given
DELETE FROM tag_text_model;
