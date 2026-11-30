-- WHAT ONLY F95ZONE HAS, beside the application's tables in the same source database.

-- The thread page of every game: for which version it was read, whether a session was seen (a
-- guest is not shown the spoilers), whether the site refused it at a version, when its reviews
-- were read and how many the thread header counted then
CREATE TABLE f95_thread (
    item_id               VARCHAR(200) PRIMARY KEY,
    details_version       VARCHAR(500),
    details_fetched_at    TIMESTAMP WITH TIME ZONE,
    logged_in             BOOLEAN,
    -- A stored copy made before the header's rating was read from the right place: downloaded again
    details_outdated      BOOLEAN DEFAULT FALSE NOT NULL,
    refused_version       VARCHAR(500),
    refused_status        INT,
    review_count          INT,
    reviews_fetched_at    TIMESTAMP WITH TIME ZONE,
    reviews_fetched_count INT,
    -- The tag names the thread page lists: what the names of the feed's tag ids are worked out from
    thread_tags           CLOB
);

-- The prefixes of the site — engine, status, other — and the group each is of
CREATE TABLE f95_prefix (
    id         INT PRIMARY KEY,
    name       VARCHAR(200) NOT NULL,
    group_name VARCHAR(100)
);

-- The tags whose names were worked out from the thread pages rather than given by the site's
-- dictionary: they are worked out again as a whole, and the dictionary replaces them
CREATE TABLE f95_inferred_tag (
    id INT PRIMARY KEY
);
