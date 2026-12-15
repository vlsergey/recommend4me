-- A work removed from the library is journaled in its site's file (owner, 2026-12-15: "removals - through journals";
-- "or through soft deletes followed by the deletion of the rows"; "task arguments are not allowed; only an anchor, and
-- it must be a date"): when its removal was begun and when its item went - what a stop cut short is finished by them -,
-- and when its document was taken out of the index of the list and out of the index of the search, each waiting
-- between the two; the row goes once both are. No longer the keys kept with the works of the queue.
CREATE TABLE removed_item (
    item_id BIGINT NOT NULL PRIMARY KEY,
    removed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    gone_at TIMESTAMP WITH TIME ZONE,
    unlisted_at TIMESTAMP WITH TIME ZONE,
    unsearched_at TIMESTAMP WITH TIME ZONE,
    removing_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN gone_at IS NULL THEN removed_at END),
    unlisting_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN gone_at IS NOT NULL AND unlisted_at IS NULL THEN gone_at END),
    unsearching_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
        CASE WHEN gone_at IS NOT NULL AND unsearched_at IS NULL THEN gone_at END)
);
CREATE INDEX removed_item_removing ON removed_item(removing_waits);
CREATE INDEX removed_item_unlisting ON removed_item(unlisting_waits);
CREATE INDEX removed_item_unsearching ON removed_item(unsearching_waits);
