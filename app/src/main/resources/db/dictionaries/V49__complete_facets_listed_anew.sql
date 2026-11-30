-- The works the user said a facet's values of are all named, dated as an answer on them dates a work (WorkChanges): the
-- index of the list kept the values the drafts and the model gave them besides the user's own, and now keeps those
-- alone (ListRows.shown, 2026-11-30: "why are Marvel and DC still here"); it writes them anew, and the stages over the
-- works that read the answers do them again. The user says it by hand: few works.
UPDATE normalized_work SET changed_at = CURRENT_TIMESTAMP, answers_at = CURRENT_TIMESTAMP
WHERE id IN (SELECT work FROM work_facet_complete);
