-- The last observation of the work's own page, independent of catalogue data, ratings and the work's other sites.
-- A successful visit also dates the observation, so an older saved page cannot undo it.
CREATE TABLE item_availability (
    item_id BIGINT PRIMARY KEY REFERENCES item(internal_id),
    reason VARCHAR(24),
    checked_at TIMESTAMP(9) WITH TIME ZONE NOT NULL
);
