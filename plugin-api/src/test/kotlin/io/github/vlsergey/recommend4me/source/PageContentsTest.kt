package io.github.vlsergey.recommend4me.source

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageContentsTest {
    private val at = Instant.EPOCH
    private val item = ItemHead("5852471", "/readfic/5852471", "Title")

    private fun profile(role: String, person: String, work: String, whole: Boolean = false) =
        PageContents.read { context ->
            val id = context.items.idsOf(listOf(work)).getValue(work)
            val members = listOf(FacetValue(person, person))
            if (whole) context.items.setFacet(id, role, members)
            else PageContents.merge(context.items, id, role, members, members)
            assertEquals(listOf(person), context.items.facets(id)[role])
        }

    @Test
    fun `a removal invalidates the keys but preserves the source operations including nested downloads`() {
        val store = MemorySourceContext()
        val page = CapturedPage(item.url, "stored", at)
        val result =
            PageContents.capture(store) { context ->
                val id = context.items.upsert(item.copy(updatedAt = at), at).id
                assertEquals(at, context.items.latestUpdate())
                context.keepPage("first", "old API", null)
                context.keepPage(page, id, listOf("head:${item.siteId}"))
                context.items.remove(id)
                assertEquals(0, context.items.count())
                emptyList()
            }
        assertEquals(mapOf("first" to "old API", page.url to page.html), store.pages)
        assertTrue(result.keys.isEmpty())
    }

    @Test
    fun `capture returns the writes of one real reading with the store's numbers`() {
        val source = MemorySourceContext()
        source.items.upsert(item.copy(siteId = "another"), at)
        val extra = mutableListOf<String>()
        var calls = 0
        val result =
            PageContents.capture(source, extra = extra) { page ->
                calls++
                assertNull(page.items.idOf(item.siteId))
                assertNull(page.jobState("none"))
                val written = page.items.upsert(item, at)
                assertTrue(written.changed)
                val id = written.id
                assertEquals(2L, id)
                assertEquals(id, page.items.idOf(item.siteId))
                assertEquals(item.siteId, page.items.find(id)?.siteId)
                page.items.saveParts(id, listOf(PartData("one", 0, null, "Text", null)), true)
                page.items.saveReviews(id, listOf(ReviewData("reply", null, null, "Review", null)))
                page.items.placeInSeries(id, "7", 1)
                page.signals.setSignal(id, "liked", "yes")
                page.authorWorks("1", mapOf(AuthorRole.COAUTHOR to 1))
                extra += PageContents.key("link", "another")
                listOf(id, id)
            }
        assertEquals(1, calls)
        assertEquals(listOf(2L, 2L), result.items)
        assertEquals(mapOf("one" to true), source.items.parts(2))
        assertEquals(mapOf("reply" to "Review"), source.items.reviewContents(2))
        assertEquals(1, source.seriesPlaces["7"]?.get(item.siteId))
        assertEquals("yes", source.withSignal("liked")[item.siteId])
        assertEquals(1, source.authorWorks["1"]?.get(AuthorRole.COAUTHOR))
        assertContains(result.keys, "chapter:5852471:one")
        assertContains(result.keys, "comment:5852471:reply")
        assertContains(result.keys, "order:7:5852471")
        assertContains(result.keys, "signal:5852471:liked")
        assertContains(result.keys, "count:1:COAUTHOR")
        assertContains(result.keys, "x:link:another")
    }

    @Test
    fun `an additive profile records its own member even on a second visit but never the copied members`() {
        val source = MemorySourceContext()
        val id = source.items.upsert(item, at).id
        val other = FacetValue("167865", "Another editor")
        PageContents.merge(source.items, id, "beta", listOf(other), listOf(other))
        fun visit(person: FacetValue) =
            PageContents.capture(source) { page ->
                val known = page.items.idsOf(listOf(item.siteId, "absent"))
                assertEquals(mapOf(item.siteId to id), known)
                val existing = page.items.facets(id)["beta"].orEmpty().map { FacetValue(it, "Editor") }
                val combined = (existing + person).distinctBy { it.key }
                PageContents.merge(page.items, id, "beta", combined, listOf(person))
                listOf(id)
            }
        assertEquals(profile("beta", "2583506", item.siteId), visit(FacetValue("2583506", "Name")).keys)
        assertEquals(listOf("v:5852471:beta:2583506"), visit(FacetValue("2583506")).keys)
        assertEquals(listOf("167865", "2583506"), source.items.facets(id)["beta"])
    }

    @Test
    fun `unresolved numbers invalidate the keys without interrupting the parser or losing its result`() {
        val source = MemorySourceContext()
        val id = source.items.upsert(item, at).id
        val result =
            PageContents.capture(source, extra = listOf(PageContents.key("partial"))) { page ->
                page.items.setTexts(id, mapOf("summary" to "Summary"))
                page.authorPlaces("1", listOf("/profile"))
                listOf(id)
            }
        assertEquals(ParsedPage(listOf(id)), result)
        assertEquals("Summary", source.texts[item.siteId]?.get("summary"))
        assertEquals(listOf("/profile"), source.authorPlaces["1"])
        assertEquals(result, PageContents.capture(source, extra = listOf("partial")) { listOf(id) })
        assertFailsWith<IllegalArgumentException> {
            PageContents.capture(source) { throw IllegalArgumentException("page") }
        }
    }

    @Test
    fun `a profile names one person in one role on one work`() {
        val beta = profile("beta", "2583506", item.siteId)
        val roster = profile("beta", "2583506", item.siteId, whole = true)
        assertTrue(roster.containsAll(beta))
        assertFalse(beta.containsAll(roster))
        assertEquals(setOf("v:5852471:beta:2583506"), beta.map(PageContents::group).toSet())
        val others =
            listOf(
                profile("beta", "167865", item.siteId),
                profile("gamma", "2583506", item.siteId),
                profile("beta", "2583506", "11619102"),
                profile("alpha", "2583506", item.siteId),
            )
        for (other in others) {
            assertFalse(other.containsAll(beta))
            assertNotEquals(beta.map(PageContents::group), other.map(PageContents::group))
        }
    }

    @Test
    fun `delimiters and escapes in the site's keys do not join them to other keys`() {
        assertNotEquals(PageContents.key("tag", "a:b", "c"), PageContents.key("tag", "a", "b:c"))
        assertNotEquals(PageContents.key("tag", "a:b"), PageContents.key("tag", "a%3Ab"))
        assertNotEquals(PageContents.key("tag"), PageContents.key("tag", ""))
        assertNotEquals(profile("field:x", "a", "b"), profile("field", "x:a", "b"))
        val extra = mutableListOf<String>()
        val result = PageContents.read(extra = extra) { extra += PageContents.key("v", "a:b", "c") }
        assertEquals(listOf("x:v:a%3Ab:c"), result)
        assertEquals(result, result.map(PageContents::group))
    }

    @Test
    fun `the same fields are covered despite new values and different numbering inside a reading`() {
        fun card(title: String, earlier: Boolean) = PageContents.read { page ->
            if (earlier) page.items.idOf("11619102")
            val id = page.items.upsert(item.copy(title = title, version = title, updatedAt = at), at).id
            assertEquals(id, page.items.idOf(item.siteId))
            page.items.availability(id, null, at)
            page.items.setNumbers(id, mapOf("likes" to if (earlier) 1.0 else null))
            page.items.setTexts(id, mapOf("summary" to title))
            page.items.setTexts(id, mapOf("summary" to title))
            page.items.setPictures(id, listOf("/cover"))
            page.signals.setSignal(id, "liked", null)
        }
        val before = card("First", true)
        assertEquals(before, card("New", false))
        assertEquals(before.distinct(), before)
        assertContains(before, "text:5852471:summary")
        assertContains(before, "num:5852471:likes")
        assertContains(before, "signal:5852471:liked")
        assertEquals(setOf("w:5852471"), before.map(PageContents::group).toSet())
    }

    @Test
    fun `a table of contents and a chapter do not replace each other`() {
        val part = PartData("one", 0, "Heading", null, at)
        fun parts(data: PartData, whole: Boolean) = PageContents.read { page ->
            val id = requireNotNull(page.items.idOf(item.siteId))
            page.items.saveParts(id, listOf(data), whole)
        }
        val contents = parts(part, true)
        val chapter = parts(part.copy(content = "Text"), false)
        assertFalse(contents.containsAll(chapter))
        assertFalse(chapter.containsAll(contents))
        assertFalse(parts(part.copy(id = "two", content = "Text"), true).containsAll(chapter))
        assertTrue(parts(part.copy(content = "Text"), true).containsAll(contents + chapter))
        assertEquals(setOf("toc:5852471", "part:5852471:one"), contents.map(PageContents::group).toSet())
        assertContains(chapter.map(PageContents::group), "chapter:5852471:one")
    }

    @Test
    fun `reviews and membership in a series preserve per-work and whole-series information`() {
        val written = PageContents.read { page ->
            val id = requireNotNull(page.items.idOf(item.siteId))
            page.items.saveReviews(id, listOf(ReviewData("reply", "author", 1.0, "Review", at)))
            page.items.keepSeries(
                SeriesData("7", "/series/7", "Title", "Description", "status", at, at, listOf(SeriesWork(id)), true)
            )
        }
        val placement = PageContents.read { page ->
            page.items.placeInSeries(requireNotNull(page.items.idOf(item.siteId)), "7", 1)
        }
        assertContains(written, "comment:5852471:reply")
        assertContains(written, "seriesWhole:7")
        assertTrue(written.containsAll(placement))
        assertFalse(placement.containsAll(written))
        assertEquals(
            setOf("review:5852471:reply", "seriesWhole:7", "series:7", "member:7:5852471"),
            written.map(PageContents::group).toSet(),
        )
    }

    @Test
    fun `a parent link leaves the full list of parents and a synonym leaves the other names open`() {
        fun dictionary(whole: Boolean) = PageContents.read { page ->
            page.authorWorks("1", mapOf(AuthorRole.COAUTHOR to 1))
            page.authorPlaces("1", listOf("/profile"))
            page.items.nameFacetValues("tag", mapOf("2" to "Name"))
            page.items.describeFacetValues("tag", mapOf("2" to "Description"))
            page.items.setFacetValueSynonyms("tag", mapOf("2" to mapOf("3" to "Alias")), whole)
            page.items.setFacetValueParents("tag", mapOf("2" to listOf("4")), whole)
            page.items.setTagFandoms(mapOf("2" to listOf("5")))
        }
        val partial = dictionary(false)
        val all = dictionary(true)
        assertContains(partial, "count:1:COAUTHOR")
        assertContains(partial, "synonym:tag:2:3")
        assertContains(partial, "parent:tag:2:4")
        assertContains(partial, "fandom:2:5")
        assertTrue(all.containsAll(partial))
        assertFalse(partial.containsAll(all))
        assertEquals(all.map(PageContents::group).toSet(), partial.map(PageContents::group).toSet())
    }

    @Test
    fun `a reading needing other data provides no evidence even after earlier writes`() {
        val unsupported =
            listOf<(SourceContext) -> Unit>(
                { it.database },
                { it.settings },
                { it.keepPage(item.url, "", null) },
                { it.keepPage(CapturedPage(item.url, "", at), null, emptyList()) },
                { it.gradedItems() },
                { it.inOrder(emptyList()) },
                { it.jobState("job") },
                { it.inBackground("job") {} },
                { it.items.find(1) },
                { it.items.remove(1) },
                { it.items.count() },
                { it.items.latestUpdate() },
                { it.items.facetDescriptions("f", emptyList()) },
                { it.items.keysOfItemsWith("f", emptyList()) },
                { it.items.valuesByUses("f", 0, 1) },
                { it.items.reviewIds(1) },
                { it.items.reviewContents(1) },
                { it.items.parts(1) },
                { it.items.contents(1) },
            )
        for (attempt in unsupported) {
            val keys =
                PageContents.read(extra = listOf(PageContents.key("partial"))) { page ->
                    page.items.upsert(item, at)
                    attempt(page)
                }
            assertTrue(keys.isEmpty())
        }
        val swallowed = PageContents.read { page ->
            page.items.upsert(item, at)
            assertTrue(runCatching { page.database }.isFailure)
        }
        assertTrue(swallowed.isEmpty())
        assertFailsWith<IllegalArgumentException> { PageContents.read { throw IllegalArgumentException("page") } }
    }
}
