-- The model of the words to a character keeps when examples it learns of last came - an item giving one changed, the
-- authors' manners or the tags made anew - beside when it was fitted (owner, 2026-12-15: "task arguments are not
-- allowed"): it is fitted again while they came after it. The items the queue kept waiting before are not kept apart
-- any more: the model kept waits once.
ALTER TABLE work_size_model ADD COLUMN examples_at TIMESTAMP WITH TIME ZONE;
UPDATE work_size_model SET examples_at = CURRENT_TIMESTAMP;
