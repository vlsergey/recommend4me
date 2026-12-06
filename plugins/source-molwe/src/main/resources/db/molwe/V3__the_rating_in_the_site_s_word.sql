-- THE RATING IN THE SITE'S OWN WORD (owner, 2026-12-06: "the values are kept in the database in the form closest to
-- the site"): the column of the age rating's step is the site's rating, 0+ to 21+; the step each is, the plugin's word
-- of it, read with the work's values, never kept (Molwe.schema). A step of one rating is turned back to it; G is both
-- 0+ and 6+, told apart by the page read again (parser 2) alone. The rows of the age rating written of it go.
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating ENUM('0+', '6+', '12+', '16+', '18+', '21+');
UPDATE item SET facet_rating = CASE CAST(facet_age_rating_site AS VARCHAR)
        WHEN 'pg-13' THEN '12+'
        WHEN 'r' THEN '16+'
        WHEN 'nc-17' THEN '18+'
        WHEN 'nc-21' THEN '21+'
    END
    WHERE facet_age_rating_site IS NOT NULL;
DROP INDEX IF EXISTS item_by_facet_age_rating_site;
ALTER TABLE item DROP COLUMN facet_age_rating_site;
DELETE FROM item_facet WHERE facet IN ('age-rating-site', 'age-rating');
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
