-- The last change to the training works shared by the fields of a site.
-- A request to check just one field still dates changed_at alone.
ALTER TABLE model_auto_changes ADD COLUMN works_changed_at TIMESTAMP WITH TIME ZONE;

-- The input date of the last pass that changed this field's model or its cutoff.
-- Later fields of the same pass have already seen it. Earlier passes have not.
ALTER TABLE facet_suggester ADD COLUMN output_at TIMESTAMP WITH TIME ZONE;
