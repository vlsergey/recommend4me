-- How many sites of a normalized series have a work of its series there no other site has an item of (alone_sites):
-- what the list of the series is filtered by (owner, 2026-12-03), made with the series (series.SeriesColumns) and
-- counted of the series kept by the next migration (series.V61__series_alone_sites_counted)
ALTER TABLE normalized_series ADD COLUMN alone_sites INT NOT NULL DEFAULT 0;
