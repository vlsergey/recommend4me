-- THE RATING IN THE SITE'S OWN WORD (owner, 2026-12-06: "the values are kept in the database in the form closest to
-- the site"): the column of the age rating's step is the site's rating, General, PG-13, R or NC-17; the step each is,
-- the plugin's word of it, read with the work's values, never kept (FanficsMe.schema). Every step is one rating of the
-- site: the step kept turned back to it, and the rows of the age rating written of it go.
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating ENUM('General', 'PG-13', 'R', 'NC-17');
UPDATE item SET facet_rating = CASE CAST(facet_age_rating_site AS VARCHAR)
        WHEN 'g' THEN 'General'
        WHEN 'pg-13' THEN 'PG-13'
        WHEN 'r' THEN 'R'
        WHEN 'nc-17' THEN 'NC-17'
    END
    WHERE facet_age_rating_site IS NOT NULL;
DROP INDEX IF EXISTS item_by_facet_age_rating_site;
ALTER TABLE item DROP COLUMN facet_age_rating_site;
DELETE FROM item_facet WHERE facet IN ('age-rating-site', 'age-rating');
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
