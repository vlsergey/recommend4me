-- No work of the queue keeps keys any more (owner, 2026-12-15: "task arguments are not allowed; only an anchor, and it
-- must be a date"): the names of the authors to key are dated in the sites' dictionaries, the removals journaled in
-- the sites' files, the models of the fields, a facet fitted anew, a facet's methods compared and what a model that
-- had not seen a graded work says dated in their rows of the model databases.
DROP TABLE queued_key;
-- The works of the queue of before that named a facet, an item or a type now of a source each: planned anew by what
-- their rows say as they come
DELETE FROM queued_task WHERE what IN ('keyNamedValues', 'compareFieldMethods', 'searchFieldModelAnew')
    AND facet IS NOT NULL;
DELETE FROM queued_task WHERE what = 'fitHeldOutModel' AND item IS NOT NULL;
DELETE FROM queued_task WHERE what IN ('removeSiteItems', 'removeSiteItemTexts') AND source_id IS NULL;
