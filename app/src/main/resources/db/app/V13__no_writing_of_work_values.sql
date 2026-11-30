-- The prediction of a work opened is written by no task any more (owner, 2026-11-30: the card of a work is prepared
-- with no write to a database; the stage of the predictions of the works writes the list's): what the queue keeps of
-- it goes
DELETE FROM queued_key WHERE task_key LIKE 'writeWorkValues' || CHAR(9) || '%' OR task_key = 'writeWorkValues';
DELETE FROM queued_task WHERE what = 'writeWorkValues';
DELETE FROM task_run WHERE what = 'writeWorkValues';
