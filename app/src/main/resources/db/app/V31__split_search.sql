-- The two new tasks resume from the dates of their own rows, including any unfinished old work.
DELETE FROM task WHERE what = 'indexWorkTexts';
