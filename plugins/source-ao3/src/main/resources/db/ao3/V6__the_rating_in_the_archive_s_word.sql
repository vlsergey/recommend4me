-- THE RATING IN THE ARCHIVE'S OWN WORD (owner, 2026-12-06: "the values are kept in the database in the form closest to
-- the site"): the column of the age rating's step is the archive's rating, "Not Rated" among them; the step each is, the
-- plugin's word of it, read with the work's values, never kept (Ao3.schema). Every step is one rating of the archive:
-- the step kept turned back to it, and the rows of the age rating written of it go. A work "Not Rated" had none kept:
-- its page read again (parser 6) tells it.
ALTER TABLE item ADD COLUMN IF NOT EXISTS facet_rating
    ENUM('Not Rated', 'General Audiences', 'Teen And Up Audiences', 'Mature', 'Explicit');
UPDATE item SET facet_rating = CASE CAST(facet_age_rating_site AS VARCHAR)
        WHEN 'g' THEN 'General Audiences'
        WHEN 'pg-13' THEN 'Teen And Up Audiences'
        WHEN 'r' THEN 'Mature'
        WHEN 'nc-17' THEN 'Explicit'
    END
    WHERE facet_age_rating_site IS NOT NULL;
DROP INDEX IF EXISTS item_by_facet_age_rating_site;
ALTER TABLE item DROP COLUMN facet_age_rating_site;
DELETE FROM item_facet WHERE facet IN ('age-rating-site', 'age-rating');
CREATE INDEX IF NOT EXISTS item_by_facet_rating ON item(facet_rating);
