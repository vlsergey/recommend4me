-- The rows of the queue of two kinds of work that are no more go (the queue skips a row of a kind it knows not, and
-- would keep it for ever): the reading of the scorers' input, read by their comparison itself (0f0493c9), and the
-- projection of the pieces of the texts, the pieces made when a place is asked for and kept nowhere (owner, 2026-12-15:
-- no index larger than the text it indexes).
DELETE FROM task WHERE what IN ('readScorerInput', 'fitPieceProjection');
