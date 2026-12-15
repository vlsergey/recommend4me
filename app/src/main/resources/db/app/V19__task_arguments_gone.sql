-- A task of the queue takes no arguments (owner, 2026-12-15: "task arguments are not allowed; only an anchor, and it
-- must be a date"): what it is to do it finds by the dates and the conditions of the rows themselves, and the keys kept
-- with it go, the start planning by those rows what waits.
-- The pictures are analysed of every source by a task of its own: the analysis of every source's pictures goes.
DELETE FROM queued_key WHERE task_key LIKE 'analyseSiteItemPictures' || CHAR(9) || '%';
DELETE FROM queued_task WHERE what = 'analyseSiteItemPictures' AND source_id IS NULL;
-- The sites' fandoms whose works are to be counted are dated in the dictionaries (V106), every one counted once.
DELETE FROM queued_key WHERE task_key LIKE 'countFandomWorks' || CHAR(9) || '%';
-- The normalized fandoms whose names are to be worked out again are dated in the dictionaries (V107), every one named
-- once.
DELETE FROM queued_key WHERE task_key LIKE 'renameFandoms' || CHAR(9) || '%';
-- The tags whose works are to be removed are dated in the dictionaries (V108), every one keeping its works out
-- removing them once.
DELETE FROM queued_key WHERE task_key LIKE 'keepOutWorks' || CHAR(9) || '%';
-- What the sites said of their tags is dated in their files (V82): relating the tags by it goes of every site apart.
DELETE FROM queued_key WHERE task_key LIKE 'relateTagsBySites' || CHAR(9) || '%';
DELETE FROM queued_task WHERE what = 'relateTagsBySites' AND source_id IS NULL;
-- The words "different" wait to be checked against their series by their own dates (V109), of every type at once.
DELETE FROM queued_key WHERE task_key LIKE 'eraseDifferentInSeries' || CHAR(9) || '%';
DELETE FROM queued_task WHERE what = 'eraseDifferentInSeries' AND type_id IS NOT NULL;
-- The model of the sizes keeps when examples came beside when it was fitted (model V85): the items it was told of go.
DELETE FROM queued_key WHERE task_key LIKE 'measureWorkSizes' || CHAR(9) || '%';
