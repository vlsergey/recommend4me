-- THE VERSIONS OF A CHARACTER MERGED INTO THEIR ORIGINALS, BOTH KEPT (owner, 2026-12-10): a version of a character the
-- catalogue tells (universe_character.original_id) is now merged into its original by the relation of V90 unless the
-- user said they are two — before this, by the user's word alone. What a version is merged into is decided as its
-- universe is read (CharacterSameness): every universe holding a version not merged is read anew after the start, as
-- one asked in other languages, and decided so; nothing guessed here of what the application decides there.
UPDATE universe u SET languages = NULL
WHERE EXISTS (
    SELECT 1 FROM universe_character c
    WHERE c.catalogue = u.catalogue AND c.universe_id = u.universe_id
      AND c.original_id IS NOT NULL AND c.main_id IS NULL
);
