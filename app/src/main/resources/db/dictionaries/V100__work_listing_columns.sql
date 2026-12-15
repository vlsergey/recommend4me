-- A normalized work keeps when the documents of its items were last asked to be written anew by the user's word on it,
-- and waits since its change after it (owner, 2026-12-15: "there must be no tasks of several anchors; make it dates by
-- the model of the data too"): dated as the indexes of before wrote them by V101, the index of the waiting made by V102,
-- once they are.
ALTER TABLE normalized_work ADD COLUMN listed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE normalized_work ADD COLUMN listing_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN listed_at
    IS NULL OR listed_at < changed_at THEN changed_at END);

-- A change of the dictionaries keeps when its documents were asked to be written anew (owner, 2026-12-15: "make a
-- journal of the changes, but do not forget to clean it, say, 7 days"): it waits till then, and goes 7 days after.
ALTER TABLE dictionary_change ADD COLUMN applied_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE dictionary_change ADD COLUMN applying_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN
    applied_at IS NULL THEN changed_at END);
