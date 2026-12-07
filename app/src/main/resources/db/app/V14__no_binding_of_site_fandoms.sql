-- The binding of the sites' fandoms a migration of a source left of no universe is no task any more, and a calibration
-- kept in the format of another version no reason (2026-12-07: what an older version kept is a migration's, the
-- application's start no more converts it): what the queue keeps of them goes, the works they were planned with stay
DELETE FROM queued_key WHERE task_key LIKE 'bindSiteFandoms' || CHAR(9) || '%' OR task_key = 'bindSiteFandoms';
DELETE FROM queued_task WHERE what = 'bindSiteFandoms';
DELETE FROM task_run WHERE what = 'bindSiteFandoms';
UPDATE queued_task SET reasons = REGEXP_REPLACE(REGEXP_REPLACE(reasons, '(^|,)calibrationFormat(=[0-9]+)?', ''), '^,', '')
WHERE reasons LIKE '%calibrationFormat%';
