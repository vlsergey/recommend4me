-- H2 2.4.240 keeps the creating session as the comparator of a constant IN set.
-- A pool may retire that connection while others still use this database.
ALTER TABLE task DROP CONSTRAINT task_status;
ALTER TABLE task DROP CONSTRAINT task_outcome;
ALTER TABLE task ADD CONSTRAINT task_status CHECK (
    CASE status WHEN 'scheduled' THEN TRUE WHEN 'running' THEN TRUE WHEN 'done' THEN TRUE ELSE FALSE END
);
ALTER TABLE task ADD CONSTRAINT task_outcome CHECK (
    CASE last_outcome WHEN 'done' THEN TRUE WHEN 'failed' THEN TRUE WHEN 'givenUp' THEN TRUE ELSE last_outcome IS NULL END
);
