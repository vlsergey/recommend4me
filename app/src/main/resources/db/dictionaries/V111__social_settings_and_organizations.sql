-- Social settings and organizations follow place and time (docs/tagging.md, section 2).
UPDATE tag_group SET position = position + 1 WHERE position > 8;
INSERT INTO tag_group ("KEY", position, spoiler) VALUES ('society', 9, FALSE);
