-- The tasks over the works are no longer told apart by the works they are of, the marked and rated or the others
-- (owner, 2026-12-15: "remove from the background works the split into the rated / marked / the rest"): one task of a
-- stage of a type goes over every work, the one done longest ago first, at the priority "works". Of a task planned of
-- both, the one of the marked stays; every one keyed without its works, and so its last runs.
DELETE FROM queued_task o WHERE o.works = 'other' AND EXISTS (
    SELECT 1 FROM queued_task m WHERE m.works = 'marked'
        AND REGEXP_REPLACE(m.task_key, '\t(marked|other)$', '') = REGEXP_REPLACE(o.task_key, '\t(marked|other)$', ''));
UPDATE queued_task SET task_key = REGEXP_REPLACE(task_key, '\t(marked|other)$', '') WHERE works IS NOT NULL;
UPDATE queued_task SET priority = 'works' WHERE priority IN ('markedWorks', 'otherWorks');
UPDATE task_run SET kind_key = REGEXP_REPLACE(kind_key, '\t(marked|other)$', '') WHERE works IS NOT NULL;
ALTER TABLE queued_task DROP COLUMN works;
ALTER TABLE task_run DROP COLUMN works;
