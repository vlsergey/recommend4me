package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Database
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.io.TempDir

/** The links of some tags read around them by their keys: every tag above some, every tag under others. */
class KeyedLinksTest {

    @TempDir lateinit var folder: Path

    @Test
    fun `every tag above the tags asked up and every tag under those asked down, of no fingerprint`() {
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { db ->
            val tags = TagRepository(db.dsl)
            // creature > animal > cat > kitten; plant, of no link to them
            val creature = tags.create()
            val animal = tags.create()
            val cat = tags.create()
            val kitten = tags.create()
            val plant = tags.create()
            val now = Instant.now()
            tags.relations.setParent(animal, creature, true, now)
            tags.relations.setParent(cat, animal, true, now)
            tags.relations.setParent(kitten, cat, true, now)
            fun key(id: Long) = TagRepository.key(id)

            val links = tags.relations.keyed().around(up = listOf(key(cat)), down = listOf(key(animal)))
            val hierarchy = TagHierarchy(links)
            // Up from the cat, its every ancestor
            assertEquals(setOf(key(animal), key(creature)), hierarchy.ancestors(key(cat)))
            // Down from the animal, its every descendant
            assertEquals(setOf(key(cat), key(kitten)), hierarchy.descendants(key(animal)))
            // A tag asked neither way, none
            assertEquals(emptySet(), hierarchy.ancestors(key(plant)))
            // Of some tags alone: no fingerprint of every link made of it
            assertFailsWith<IllegalStateException> { links.signature() }
        }
    }
}
