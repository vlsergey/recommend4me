-- The items waiting to be written to the index of the list, the one waiting longest first, as V76 dated them; the
-- order of the items by their changes, which the writing went by before, goes.
CREATE INDEX item_listing_waits ON item(listing_waits);
DROP INDEX item_changed_at;
