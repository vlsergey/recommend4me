-- The works waiting for the documents of their items to be asked to be written anew, the one waiting longest first, as
-- V101 dated them; the order of the works by their changes, which the writing of the list went by before, goes.
CREATE INDEX normalized_work_listing_waits ON normalized_work(listing_waits);
DROP INDEX normalized_work_changed_at;
-- The changes of the dictionaries waiting to be applied, the one waiting longest first, and those applied by when.
CREATE INDEX dictionary_change_applying_waits ON dictionary_change(applying_waits);
CREATE INDEX dictionary_change_applied ON dictionary_change(applied_at);
