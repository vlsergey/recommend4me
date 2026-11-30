-- A game of the site is for adults: the age ratings it lets every game have are R to NC-21
-- (AgeRating), which one the model works out of the tags; every game known now, the feed writes
-- the same of every game it brings
INSERT INTO item_facet (item_id, facet, value_key, position)
SELECT i.item_id, 'age-rating-site', r.value_key, r.position FROM item i, (VALUES ('r', 0), ('nc-17', 1), ('nc-21', 2)) AS r(value_key, position)
WHERE NOT EXISTS (SELECT 1 FROM item_facet f WHERE f.item_id = i.item_id AND f.facet = 'age-rating-site');
