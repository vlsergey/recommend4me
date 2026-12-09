-- The fingerprints of what a model learns of, kept with the model, come back (owner, 2026-12-09, of V80 and V81: "this
-- could have been left; what was to go were the hashes and the marks in the rows"): a facet's model fitted on the same
-- basis is kept as it was, the likeness to the user's marks made of the same marks and words kept. What is kept of
-- neither is known: every model is fitted, the likeness made, once again, the fingerprints never matching nought.
ALTER TABLE facet_suggester ADD COLUMN basis BIGINT NOT NULL DEFAULT 0 AFTER content;
ALTER TABLE facet_suggester ALTER COLUMN basis DROP DEFAULT;
ALTER TABLE mark_likeness ADD COLUMN fingerprint BIGINT NOT NULL DEFAULT 0 AFTER made_at;
ALTER TABLE mark_likeness ALTER COLUMN fingerprint DROP DEFAULT;
ALTER TABLE mark_likeness ADD COLUMN items BIGINT NOT NULL DEFAULT 0 AFTER fingerprint;
ALTER TABLE mark_likeness ALTER COLUMN items DROP DEFAULT;
