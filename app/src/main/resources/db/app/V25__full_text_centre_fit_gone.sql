-- The rows of the queue of the learning of the centre of the full-text vectors go (the queue skips a row of a kind it
-- knows not, and would keep it for ever): the centre is a constant of every site, computed outside the application
-- (owner, 2026-12-16).
DELETE FROM task WHERE what = 'fitFullTextCentre';
