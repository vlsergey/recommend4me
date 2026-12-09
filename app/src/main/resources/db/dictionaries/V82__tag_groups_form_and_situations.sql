-- TWO GROUPS OF THE TAGS MORE (docs/tagging.md, sections 2 and 8; owner, 2026-12-09): "form" - what the text is as a
-- text (a drabble, a songfic, letters or a chat, a parody, crack, a self-insert) - right after "narration", and
-- "situations" - the recurring situations its scenes are made of (one bed, bathing, cooking, a party, a road trip) -
-- right after "relationships". Neither is a spoiler group. The groups after each move one place down.

UPDATE tag_group SET position = position + 2 WHERE position > 9;
UPDATE tag_group SET position = position + 1 WHERE position > 5 AND position <= 9;
INSERT INTO tag_group ("KEY", position, spoiler) VALUES
    ('form', 6, FALSE),
    ('situations', 11, FALSE);
