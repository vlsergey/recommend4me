package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.item.ItemKey
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** The language marker and the counts of a site's item survive the same RocksDB write. */
class ItemTopsTest {
    @TempDir lateinit var folder: Path

    private val item = ItemKey("site", 1)
    private val keys = listOf(item)
    private val ru = mapOf(item to "ru")
    private val uk = mapOf(item to "uk")

    @Test
    fun `a language changed back before the next batch leaves the saved top alone even across restarts`() {
        val top = WordTop.of(listOf("идёт дождь"))
        MannerTops(folder, false).use { it.items.update(keys, mapOf(item to top), ru) }
        MannerTops(folder, false).use { store ->
            val tops = store.items
            val same = tops.update(keys, emptyMap(), ru)
            assertTrue(same.items.isEmpty())
            assertFalse(same.languageCounts)
            val moved = tops.update(keys, emptyMap(), uk)
            assertEquals(setOf(item), moved.items)
            assertTrue(moved.statistics.isEmpty())
            assertTrue(moved.languageCounts)
            val saved = tops.of(keys).getValue(item)
            assertEquals("uk", saved.language)
            assertTrue(top!!.pack().contentEquals(saved.top.pack()))
            val cleared = tops.update(keys, emptyMap(), emptyMap())
            assertTrue(cleared.languageCounts)
            assertTrue(cleared.statistics.isEmpty())
            assertNull(tops.of(keys).getValue(item).language)
            assertTrue(tops.update(keys, emptyMap(), emptyMap()).items.isEmpty())
        }
    }

    @Test
    fun `the same language still admits edited chapters and isolates their changes from language moves`() {
        MannerTops(folder, false).use { store ->
            val other = ItemKey("site", 2)
            val both = listOf(item, other)
            val tops = store.items
            fun text(s: String) = mapOf(item to WordTop.of(listOf(s)))
            tops.update(both, both.associateWith { WordTop.of(listOf("идёт дождь")) }, both.associateWith { "ru" })
            assertTrue(tops.update(keys, text("идёт дождь"), ru).items.isEmpty())
            val changed = tops.update(both, text("идёт сильный дождь"), ru + (other to "uk"))
            assertEquals(both.toSet(), changed.items)
            assertEquals(setOf(item), changed.statistics)
            assertEquals(3L, tops.of(keys).getValue(item).top.total)
            val punctuation = tops.update(keys, text("идёт сильный дождь!"), ru)
            assertEquals(setOf(item), punctuation.statistics)
            assertFalse(punctuation.languageCounts)
            val removed = tops.update(keys, mapOf(item to null), ru)
            assertEquals(setOf(item), removed.statistics)
            assertTrue(removed.languageCounts)
            assertTrue(tops.update(keys, emptyMap(), uk).items.isEmpty())
        }
    }
}
