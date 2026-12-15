-- The authors and the series waiting for their manner, the one waiting longest first, as V104 dated them; the order of
-- them by the changes of their lists of works, which the making of the manners went by before, goes.
CREATE INDEX normalized_author_manner_waits ON normalized_author(manner_waits);
DROP INDEX normalized_author_works;
CREATE INDEX normalized_series_manner_waits ON normalized_series(content_type, manner_waits);
DROP INDEX normalized_series_works;
