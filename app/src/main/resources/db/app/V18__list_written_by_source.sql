-- The index of the list is written of every source by a task of its own (owner, 2026-12-15: "there must be no tasks of
-- several anchors"), its items taken by their own dates: the keys of the items removed from the library a writing of
-- a type kept are moved to the writing of their source, planned as the writing of the type was, and the writing of a
-- type goes — the start plans the writing of every source whose items wait, by their dates.
CREATE TEMPORARY TABLE moved_key AS
SELECT task_key AS old_key,
    'writeListIndex' || CHAR(9) || REGEXP_REPLACE(task_key, '^writeListIndex\t([^\t]*)\t.*$', '$1') || CHAR(9)
        || REGEXP_REPLACE(item_key, '/[0-9]+$', '') || CHAR(9) || CHAR(9) AS new_key,
    REGEXP_REPLACE(item_key, '/[0-9]+$', '') AS source_id,
    item_key
FROM queued_key
WHERE task_key LIKE 'writeListIndex' || CHAR(9) || '%';

INSERT INTO queued_task (task_key, what, type_id, source_id, facet, item, plan_no, due, since, reasons, priority)
SELECT DISTINCT m.new_key, t.what, t.type_id, m.source_id, NULL, NULL, t.plan_no, t.due, t.since, t.reasons, t.priority
FROM moved_key m JOIN queued_task t ON t.task_key = m.old_key;

INSERT INTO queued_key (task_key, item_key) SELECT new_key, item_key FROM moved_key;

DELETE FROM queued_key WHERE task_key IN (SELECT old_key FROM moved_key);

DELETE FROM queued_task WHERE what = 'writeListIndex' AND source_id IS NULL;

DROP TABLE moved_key;
