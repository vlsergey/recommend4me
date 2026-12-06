-- THE SITE'S FLAGS KEPT AS THE SITE GIVES THEM (owner, 2026-12-06: "author.today has no rating at all; it has a flag
-- '18+'"; "the values are kept in the database in the form closest to the site"): a work's "18+", whether its full
-- text is paid for and whether the user bought it are each a BOOLEAN of the item's row — TRUE, FALSE, or NULL of a work
-- the site said nothing of. The age ratings the "18+" lets a work have are the plugin's word of the flag, read with the
-- work's values, never kept: the rows of the ratings written of it go, the flag made of them — NC-17 to NC-21 of an
-- "18+", G to R of its lack. Paid and bought were an ENUM of "yes" alone, a "no" not kept: the pages read again
-- (parser 14) tell the rest.
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_adult BOOLEAN;
UPDATE item SET facet_adult = TRUE
    WHERE internal_id IN (SELECT item_id FROM item_facet WHERE facet = 'age-rating-site' AND value_key = 'nc-17');
UPDATE item SET facet_adult = FALSE
    WHERE internal_id IN (SELECT item_id FROM item_facet WHERE facet = 'age-rating-site' AND value_key = 'g');
DELETE FROM item_facet WHERE facet IN ('age-rating-site', 'age-rating');
CREATE INDEX IF NOT EXISTS item_by_facet_adult ON item(facet_adult);

ALTER TABLE item ADD COLUMN facet_paid_flag BOOLEAN;
ALTER TABLE item ADD COLUMN facet_bought_flag BOOLEAN;
UPDATE item SET facet_paid_flag = TRUE WHERE facet_paid = 'yes';
UPDATE item SET facet_bought_flag = TRUE WHERE facet_bought = 'yes';
DROP INDEX IF EXISTS item_by_facet_paid;
DROP INDEX IF EXISTS item_by_facet_bought;
ALTER TABLE item DROP COLUMN facet_paid;
ALTER TABLE item DROP COLUMN facet_bought;
ALTER TABLE item ALTER COLUMN facet_paid_flag RENAME TO facet_paid;
ALTER TABLE item ALTER COLUMN facet_bought_flag RENAME TO facet_bought;
CREATE INDEX item_by_facet_paid ON item(facet_paid);
CREATE INDEX item_by_facet_bought ON item(facet_bought);
