-- The models of the fields of a source are fitted again by the dates of their own row (owner, 2026-12-15: "task
-- arguments are not allowed; only an anchor, and it must be a date"): when what they learn of last changed and when
-- they were last fitted, waiting between the two - no longer by the sources kept with the work of the type.
ALTER TABLE model_auto_changes ADD COLUMN changed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE model_auto_changes ADD COLUMN fitted_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE model_auto_changes ADD COLUMN fitting_waits TIMESTAMP WITH TIME ZONE GENERATED ALWAYS AS (
    CASE WHEN changed_at IS NOT NULL AND (fitted_at IS NULL OR fitted_at < changed_at) THEN changed_at END);
CREATE INDEX model_auto_changes_fitting_waits ON model_auto_changes(fitting_waits);
-- The sources the work of the type kept waiting are lost with its keys: every source's models looked at once more, a
-- facet current fitted not again (its own dates, facet_suggester.inputs_at)
UPDATE model_auto_changes SET changed_at = CURRENT_TIMESTAMP WHERE model LIKE 'fields:%';
