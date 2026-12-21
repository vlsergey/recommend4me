-- Automatic updates after edits and batches of works now share the same queue position for a given wait.
UPDATE task SET priority = 'background' WHERE priority IN ('user', 'works');
