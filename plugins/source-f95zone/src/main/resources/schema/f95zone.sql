-- version 5
-- WHAT F95ZONE'S MIGRATIONS (db/f95zone) LEAVE on the application's schema of a source's file: a new file made so at
-- once, their history begun at the last of them (Database.pluginsMade) — their migrations of the data of older files
-- never run on it. A new migration of db/f95zone changes this file too.

-- The thread page of every game, by the application's number of the game (item.internal_id): for which version it was
-- read, whether a session was seen, whether the site refused it at a version, when its reviews were read and how many
-- the thread header counted then, the tag names it lists
CREATE TABLE f95_thread (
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

-- The prefixes of the site — engine, status, other — and the group each is of
CREATE TABLE f95_prefix (
    id         INT PRIMARY KEY,
    name       VARCHAR(200) NOT NULL,
    group_name VARCHAR(100)
);

-- The tags whose names were worked out from the thread pages rather than given by the site's dictionary
CREATE TABLE f95_inferred_tag (
    id INT PRIMARY KEY
);

-- A column of the item's row for every text the site gives its works (item/ItemTexts.kt, SiteTexts.columnOf)
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_overview CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_genre CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_notes CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_changelog_latest CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_changelog CHARACTER VARYING;
ALTER TABLE item ADD COLUMN IF NOT EXISTS site_text_attributes CHARACTER VARYING;
