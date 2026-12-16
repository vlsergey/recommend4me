-- The directions of the sets are a constant of every content type and kind of set, brought by the version of the
-- application (owner, 2026-12-16: "a constant of the type and the field"), no more fitted of the type's own catalogue:
-- every item whose set was made by those of before is asked to be made again, its source's work taking it as one it
-- never did.
UPDATE item SET sets_made_at = NULL WHERE internal_id IN (SELECT item_id FROM set_vector);
