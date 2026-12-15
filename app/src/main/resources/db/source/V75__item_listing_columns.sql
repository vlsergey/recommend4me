-- An item keeps when its document of the index of the list was last written, and waits to be written anew since its
-- change after it — or, never written, since its change or its reading (owner, 2026-12-15: "there must be no tasks of
-- several anchors; make it dates by the model of the data too"): dated as the index of before wrote them by V76, the
-- index of the waiting made by V77, once they are.
ALTER TABLE item ADD COLUMN listed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE item ADD COLUMN listing_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (CASE WHEN listed_at IS NULL
    THEN COALESCE(changed_at, updated_at) WHEN listed_at < changed_at THEN changed_at END);
