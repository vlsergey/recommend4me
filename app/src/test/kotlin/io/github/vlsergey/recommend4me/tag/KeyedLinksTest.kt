package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Database
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

/** The links of some tags read around them by their keys: every tag above some, every tag under others. */
class KeyedLinksTest {

    @TempDir lateinit var folder: Path

    @Test
    fun `every tag above the tags asked up and every tag under those asked down`() {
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
            val links = tags.relations.keyed().around(up = listOf(cat), down = listOf(animal))
            val hierarchy = TagHierarchy(links)
            // Up from the cat, its every ancestor
            assertEquals(setOf(animal, creature), hierarchy.ancestors(cat))
            // Down from the animal, its every descendant
            assertEquals(setOf(cat, kitten), hierarchy.descendants(animal))
            // A tag asked neither way, none
            assertEquals(emptySet(), hierarchy.ancestors(plant))
        }
    }
}
