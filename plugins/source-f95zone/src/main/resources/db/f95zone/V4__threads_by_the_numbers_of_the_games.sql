-- The thread of a game bound to it by the application's number of the game (item.internal_id), not by the site's id
-- of its thread (item.site_id): a site that changes its ids changes item.site_id alone. A new table filled from the
-- old one by the games' numbers, then put in its place: a number and a site's id may be the same digits, and an update
-- in place would meet a key of a row not moved yet. A thread of a game no longer kept goes.

CREATE TABLE f95_thread_by_number (
    item_id               BIGINT PRIMARY KEY,
    details_version       VARCHAR(500),
    details_fetched_at    TIMESTAMP WITH TIME ZONE,
    logged_in             BOOLEAN,
    details_outdated      BOOLEAN DEFAULT FALSE NOT NULL,
    refused_version       VARCHAR(500),
    refused_status        INT,
    review_count          INT,
    reviews_fetched_at    TIMESTAMP WITH TIME ZONE,
    reviews_fetched_count INT,
    thread_tags           CLOB
);

INSERT INTO f95_thread_by_number
SELECT i.internal_id, t.details_version, t.details_fetched_at, t.logged_in, t.details_outdated, t.refused_version,
       t.refused_status, t.review_count, t.reviews_fetched_at, t.reviews_fetched_count, t.thread_tags
FROM f95_thread t
JOIN item i ON i.site_id = t.item_id;

DROP TABLE f95_thread;
ALTER TABLE f95_thread_by_number RENAME TO f95_thread;
