-- THE AGE RATINGS OF A GAME NOT KEPT (owner, 2026-12-06: "the values are kept in the database in the form closest to
-- the site"): the site says nothing of a game's age — every game of it is for adults, R to NC-21, the plugin's word of
-- every game, read with its values (F95Zone.schema) — so the rows V2 and the feed wrote of every game go.
DELETE FROM item_facet WHERE facet IN ('age-rating-site', 'age-rating');
