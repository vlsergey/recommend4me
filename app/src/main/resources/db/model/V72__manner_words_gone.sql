-- The manners are tops of the words of every work's own text, kept with the language of the work (manner.MannerTops),
-- the authors' and the series' on the normalized authors and series (dictionaries V50): no words fitted on every text
-- of the type any more (owner, 2026-12-01: "computing anything average over the type makes no sense"), nor the
-- standardised manners of the authors and the series, nor the count of the changes they were fitted again by
DROP TABLE group_manner;
DROP TABLE manner_words;
DELETE FROM model_auto_changes WHERE model = 'manner';
