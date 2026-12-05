-- The reviews and their vectors are kept outside the database, in the source's store of reviews (ReviewStore, owner
-- 2026-12-05): moved there by the migration before this one (V58, a migration of the application's own code)
DROP TABLE review;
