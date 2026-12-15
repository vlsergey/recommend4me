-- The queue of the background works as one row of every kind of work and of what it is of (owner, 2026-12-15: "one
-- table describing the task: not a queue of tasks with arguments, but a queue of the possible kinds of tasks"): its
-- code (what), its scope - common to every work and site, of a content type, of a source (its type with it) -, its key
-- the three; its status (scheduled, running, done), the anchor of its next run and its plan; the anchor, the dates and
-- the results of its last run, and how long its last five runs not given up took. Filled of the queue and the runs kept
-- before by the next migration, which knows the sources' types.
CREATE TABLE task (
    what VARCHAR(100) NOT NULL,
    scope VARCHAR(10) NOT NULL,
    type_id VARCHAR(100),
    source_id VARCHAR(100),
    status VARCHAR(10) NOT NULL,
    next_anchor TIMESTAMP WITH TIME ZONE,
    due TIMESTAMP WITH TIME ZONE,
    reasons VARCHAR(4000),
    priority VARCHAR(20),
    plan_no BIGINT,
    last_anchor TIMESTAMP WITH TIME ZONE,
    last_began TIMESTAMP WITH TIME ZONE,
    last_ended TIMESTAMP WITH TIME ZONE,
    last_outcome VARCHAR(10),
    last_went_on BOOLEAN,
    last_reasons VARCHAR(4000),
    last_results VARCHAR(4000),
    durations BIGINT ARRAY[5],
    CONSTRAINT task_key UNIQUE NULLS NOT DISTINCT (what, type_id, source_id),
    CONSTRAINT task_scope CHECK (
        (scope = 'common' AND type_id IS NULL AND source_id IS NULL)
        OR (scope = 'type' AND type_id IS NOT NULL AND source_id IS NULL)
        OR (scope = 'source' AND type_id IS NOT NULL AND source_id IS NOT NULL)
    ),
    CONSTRAINT task_status CHECK (status IN ('scheduled', 'running', 'done')),
    CONSTRAINT task_outcome CHECK (last_outcome IN ('done', 'failed', 'givenUp'))
);
