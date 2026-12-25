-- Preserve the dates of existing plans separately from each task's own continuation anchor.
ALTER TABLE task RENAME COLUMN next_anchor TO planned_since;
ALTER TABLE task RENAME COLUMN last_anchor TO last_planned_since;
ALTER TABLE task ADD COLUMN next_anchor VARCHAR;
ALTER TABLE task ADD COLUMN last_anchor VARCHAR;
