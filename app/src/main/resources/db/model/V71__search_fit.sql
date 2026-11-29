-- How the search last learnt of the user's judgments, as every other model is told (owner, 2026-11-29: the measure of
-- the search worked out in the queue "like the other models, with their quality"): when, how long it took, of how many
-- lines judged, how the order learnt ranks every line it never saw (held_out) beside the reranker's own (reranked),
-- and the measure of every line whole as the window of the search's quality shows it (quality, JSON)
CREATE TABLE search_fit (
    id BIGINT NOT NULL PRIMARY KEY,
    fitted_at TIMESTAMP WITH TIME ZONE NOT NULL,
    millis BIGINT NOT NULL,
    lines INTEGER NOT NULL,
    held_out DOUBLE PRECISION,
    reranked DOUBLE PRECISION,
    quality CHARACTER LARGE OBJECT NOT NULL
);
