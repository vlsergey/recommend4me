-- The texts, the casts and the sets of a site's items are made by a work of each source, by the dates of the items' own
-- rows (owner, 2026-12-16: "should listen to the original events of the change of the sites' data", not to the index
-- of the list): the rows these kinds left of their content types go, the works planned anew of their sources.
DELETE FROM task WHERE what IN ('encodeSiteItemTexts', 'encodeSiteItemCasts', 'makeSiteItemSetVectors') AND scope = 'type';
