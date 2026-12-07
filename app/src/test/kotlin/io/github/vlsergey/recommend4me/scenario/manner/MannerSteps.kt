package io.github.vlsergey.recommend4me.scenario.manner

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.KeptTop
import io.github.vlsergey.recommend4me.manner.LanguageShifts
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.manner.LanguageTops
import io.github.vlsergey.recommend4me.manner.MannerGroup
import io.github.vlsergey.recommend4me.manner.TextCounts
import io.github.vlsergey.recommend4me.manner.TypeManners
import io.github.vlsergey.recommend4me.manner.WordSums
import io.github.vlsergey.recommend4me.manner.WordTop
import io.github.vlsergey.recommend4me.part.CharClasses
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.work.Works
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The manners of the works' texts: every work's top of its words kept with its language, the tops of its authors kept
 * on them, the top of the language made of the counts of every work's — and what the model reads of them, the shifts of
 * each from the language's.
 */
class MannerSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val contexts: SourceContexts,
    private val corrections: CorrectionsController,
    private val works: Works,
    private val lists: ListIndexes,
    private val background: HeldBackground,
) {
    private val type: TypeStore
        get() = stores.type(TYPE)!!

    /** The item of the work [work] of the site. */
    private fun key(work: String) = ItemKey(SITE, stores.source(SITE)!!.items.idOf(work) ?: error("No work $work"))

    /** The normalized author the author [author] of the site is bound to. */
    private fun author(author: String): Long =
        stores.source(SITE)!!.authors.bindingsOf(SITE, listOf(author)).getValue(author)

    /** The kept top of the item of the work [work] of the site, with what it was made of; none of none. */
    private fun keptOf(work: String): KeptTop? = type.mannerTops.items.of(listOf(key(work)))[key(work)]

    /** The kept top of the item of the work [work] of the site. */
    private fun topOf(work: String): WordTop = assertNotNull(keptOf(work), "the top of $work").top

    /** The work [work] of the site by the [author], in the [language] as the user says, of the chapters [text]. */
    @Given("the work {string} by the author {string} in {string}, its text:")
    fun work(work: String, author: String, language: String, text: String) =
        written(work, listOf(author), language, text)

    /**
     * The work [work] of the site by the [authors] ("<author>, <author>"), in the [language], of a text of [count]
     * words each once, none of them another work's.
     */
    @Given("the work {string} by the authors {string} in {string}, a text of {int} words of its own")
    fun wordy(work: String, authors: String, language: String, count: Int) {
        val own = letters(work.filter(Char::isDigit).toInt())
        written(work, authors.split(", "), language, (0 until count).joinToString(" ") { "сл${letters(it)}ю$own" })
    }

    /** The number [n] as a word's letters: a letter a digit. */
    private fun letters(n: Int): String = n.toString().map { 'а' + (it - '0') }.joinToString("")

    /**
     * The work [work] of the site by the [author], of no language known — none said, none the model gave —, of [text].
     */
    @Given("the work {string} by the author {string} of no language known, its text:")
    fun unknownLanguage(work: String, author: String, text: String) = written(work, listOf(author), null, text)

    /** The work [work] of the site by the [authors], in the [language] as the user says, of the chapters [text]. */
    private fun written(work: String, authors: List<String>, language: String?, text: String) {
        siteWorks.send(SITE, mapOf("work" to work, "title" to work, "annotation" to "A tale"))
        val id = key(work).id
        val context = contexts.of(SITE)
        context.items.setFacet(id, Books.AUTHOR.key, authors.map { FacetValue(it, it) })
        context.items.saveParts(id, text.split("\n\n").mapIndexed { k, t -> PartData("p$k", k, "Chapter $k", t) })
        if (language != null)
            corrections.correctFacet(
                SITE,
                id,
                FacetCorrection(facet = StandardLanguages.KEY, added = true, key = language),
            )
        background.run()
    }

    /**
     * The manners kept, a row a manner — "the top of its words", "what its text is made of", "a top as long as a top
     * is" — of "the work <work>", "the author <author>" or "the language <language>", made of "its own text" or "the
     * works <works>", a work's top in its language ("in"; "none" of a language not known).
     */
    @Then("the manners of the texts are:")
    fun manners(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val of = row["of"].orEmpty()
            val works = row["made of"].orEmpty().removePrefix("the works ")
            when (row["manner"] to of.substringBeforeLast(' ')) {
                TOP to "the work" -> ownTop(of.substringAfterLast(' '), row["in"]?.takeIf { it != NO_LANGUAGE })
                MADE_OF to "the work" -> ownCounts(of.substringAfterLast(' '))
                CUT to "the work" -> ownTopCut(of.substringAfterLast(' '))
                TOP to "the author" -> authorTop(of.substringAfterLast(' '), works)
                MADE_OF to "the author" -> authorCounts(of.substringAfterLast(' '), works)
                CUT to "the author" -> authorTopCut(of.substringAfterLast(' '), works)
                TOP to "the language" -> languageTop(of.substringAfterLast(' '), works)
                else -> error("no manner $row")
            }
        }

    /**
     * What the model reads of every work of the rows: the shifts from the top of its language of its own top and of its
     * author's; of a work of several authors, of their tops summed.
     */
    @Then("the model reads of every work the shifts of its own top and its authors' from its language:")
    fun reads(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val authors = row["authors"].orEmpty()
            if (", " in authors) readOfAuthors(row["work"].orEmpty(), authors, row["language"].orEmpty())
            else read(row["work"].orEmpty(), authors, row["language"].orEmpty())
        }

    /** The top of the item of the work [work], counted of its own text, kept with the [language] — none of none. */
    private fun ownTop(work: String, language: String?) {
        val kept = assertNotNull(keptOf(work), "the top of $work")
        assertEquals(language, kept.made.language)
        val texts = stores.source(SITE)!!.parts.contentsOf(listOf(key(work).id)).getValue(key(work).id).map { it.third }
        val made = assertNotNull(WordTop.of(texts))
        assertEquals(made.total, kept.top.total)
        assertContentEquals(made.hashes, kept.top.hashes)
        assertContentEquals(made.counts, kept.top.counts)
    }

    /** The top of a work of more words than a text's top keeps: as many as it keeps, of every word of it counted. */
    private fun ownTopCut(work: String) {
        val kept = topOf(work)
        assertTrue(kept.total > WordTop.WORDS, "more words than a text's top keeps: ${kept.total}")
        assertEquals(WordTop.WORDS, kept.size)
    }

    /**
     * What the work [work]'s text is made of, kept with its top: its words and characters as the site item's text is
     * counted apart ([io.github.vlsergey.recommend4me.part.PartCounts]), the characters by their classes.
     */
    private fun ownCounts(work: String) {
        val id = key(work).id
        val parts = stores.source(SITE)!!.parts
        val (words, chars) = parts.counts.counted(listOf(id)).getValue(id)
        val classes = parts.counts.classes(listOf(id)).getValue(id)
        fun of(vararg names: String) = names.sumOf { classes[CharClasses.NAMES.indexOf(it)].toLong() }
        val kept = assertNotNull(topOf(work).text, "the counts of $work")
        assertEquals(words.toLong(), kept.words)
        assertEquals(chars.toLong(), kept.chars)
        assertEquals(of("letters1", "letters2", "letters3"), kept.letters)
        assertEquals(of("punctuation1", "punctuation2"), kept.punctuation)
        assertEquals(of("spaces"), kept.spaces)
        assertEquals(of("breaks"), kept.breaks)
        assertEquals(of("other"), kept.other)
    }

    /** What the texts of the author [author] are made of: of their works' together, on their top and beside it. */
    private fun authorCounts(author: String, own: String) {
        val id = author(author)
        val sum = own.split(", ").fold(TextCounts.NONE) { sum, work -> sum.plus(topOf(work).text!!) }
        val kept = assertNotNull(type.groupTops.textOf(MannerGroup.AUTHOR, listOf(id))[id], "the counts of $author")
        assertContentEquals(sum.pack(), kept.pack())
        assertContentEquals(sum.pack(), type.groupTops.of(MannerGroup.AUTHOR, listOf(id)).getValue(id).text!!.pack())
    }

    private fun authorTop(author: String, own: String) {
        val kept = assertNotNull(type.groupTops.of(MannerGroup.AUTHOR, listOf(author(author)))[author(author)])
        val sum = WordSums().also { sums -> own.split(", ").forEach { sums.add(topOf(it)) } }.top(WordTop.WORDS)
        assertEquals(sum.total, kept.total)
        assertContentEquals(sum.hashes, kept.hashes)
        assertContentEquals(sum.counts, kept.counts)
    }

    /**
     * The top of an author of more words than a top keeps: as many as a top keeps, every one a word of their works', of
     * every word of them counted.
     */
    private fun authorTopCut(author: String, own: String) {
        val kept = assertNotNull(type.groupTops.of(MannerGroup.AUTHOR, listOf(author(author)))[author(author)])
        val tops = own.split(", ").map(::topOf)
        val words = tops.flatMap { it.hashes.asList() }.toSet()
        assertTrue(words.size > WordTop.WORDS, "more words than a top keeps: ${words.size}")
        assertEquals(WordTop.WORDS, kept.size)
        assertTrue(kept.hashes.all { it in words }, "every word of the author's top one of their works'")
        assertEquals(tops.sumOf { it.total }, kept.total)
    }

    private fun languageTop(language: String, own: String) {
        val kept = assertNotNull(type.mannerTops.languages.top(language), "the top of $language")
        val sum = WordSums().also { sums -> own.split(", ").forEach { sums.add(topOf(it)) } }.top(LanguageTops.WORDS)
        assertEquals(sum.total, kept.total)
        assertContentEquals(sum.hashes, kept.hashes)
        assertContentEquals(sum.counts, kept.counts)
    }

    /** What the model reads of the work [work]: its own top's and its author's shifts from the language's. */
    private fun read(work: String, author: String, language: String) {
        val clusters = works.ofKeys(type, listOf(key(work)))
        val blocks =
            TypeManners.of(type, clusters, listOf(key(work)), lists.of(TYPE), LanguageSnapshot.current(type))
                .blocks(key(work))
        val shifts = LanguageShifts(assertNotNull(type.mannerTops.languages.top(language)), TypeManners.WORDS)
        assertContentEquals(shifts.of(topOf(work)), blocks[TypeManners.WORK])
        val authorTop = type.groupTops.of(MannerGroup.AUTHOR, listOf(author(author))).getValue(author(author))
        assertContentEquals(shifts.of(authorTop), blocks[TypeManners.AUTHOR])
    }

    /** What the model reads of the work [work] of several [authors]: the shifts of their tops summed. */
    private fun readOfAuthors(work: String, authors: String, language: String) {
        val clusters = works.ofKeys(type, listOf(key(work)))
        val blocks =
            TypeManners.of(type, clusters, listOf(key(work)), lists.of(TYPE), LanguageSnapshot.current(type))
                .blocks(key(work))
        val ids = authors.split(", ").map(::author)
        val tops = type.groupTops.of(MannerGroup.AUTHOR, ids)
        assertEquals(ids.size, tops.size, "the tops of $authors")
        val sum = WordSums().also { sums -> tops.values.forEach { sums.add(it) } }.top(Int.MAX_VALUE)
        val shifts = LanguageShifts(assertNotNull(type.mannerTops.languages.top(language)), TypeManners.WORDS)
        assertContentEquals(shifts.of(sum), blocks[TypeManners.AUTHOR])
    }

    /**
     * Of the author's words of the [language]: a word of the language's first the author has not, used by the language
     * more than the least of the author's words of it, shifted below nought, every one by the same; one used less, not.
     */
    @Then("of the author {string} in {string} the words they have not are shifted as the language uses them")
    fun absent(author: String, language: String) {
        val top = type.groupTops.of(MannerGroup.AUTHOR, listOf(author(author))).getValue(author(author))
        val ofLanguage = assertNotNull(type.mannerTops.languages.top(language))
        val first = ofLanguage.first(TypeManners.WORDS)
        val shifts = LanguageShifts(ofLanguage, TypeManners.WORDS).of(top)
        val present = (0 until ofLanguage.size).filter { top.count(ofLanguage.hashes[it]) > 0 }
        val inTop = present.sumOf { top.count(ofLanguage.hashes[it]).toLong() }
        val mass = present.sumOf { ofLanguage.share(ofLanguage.hashes[it]) }
        val least = present.minOf { top.count(ofLanguage.hashes[it]) * mass / inTop }
        val absent = first.indices.filter { top.count(first[it]) == 0 }
        assertTrue(absent.isNotEmpty(), "words of $language the author has not")
        absent.forEach { k ->
            if (ofLanguage.share(first[k]) > least) assertTrue(shifts[k] < 0f, "the shift of word $k: ${shifts[k]}")
            else assertEquals(0f, shifts[k], "the shift of word $k")
        }
    }

    /**
     * What the model reads of the work of the item of [work], of several items each of a top of its own: the shifts of
     * the top of the first item the work is shown by — not of another of its items.
     */
    @Then("the model reads of the work {string} the shifts of the top of the item it is shown by from {string}")
    fun readOfShown(work: String, language: String) {
        val clusters = works.ofKeys(type, listOf(key(work)))
        val items = clusters.fullestFirst(key(work))
        assertTrue(items.size > 1, "the items of the work of $work: $items")
        val tops = type.mannerTops.items.of(items)
        assertEquals(items.size, tops.size, "a top of every item of the work of $work")
        assertTrue(tops.values.map { it.made.textHash }.distinct().size > 1, "the items' texts other")
        val blocks =
            TypeManners.of(type, clusters, listOf(key(work)), lists.of(TYPE), LanguageSnapshot.current(type))
                .blocks(key(work))
        val shifts = LanguageShifts(assertNotNull(type.mannerTops.languages.top(language)), TypeManners.WORDS)
        assertContentEquals(shifts.of(tops.getValue(items.first()).top), blocks[TypeManners.WORK])
    }

    companion object {
        private const val TOP = "the top of its words"
        private const val MADE_OF = "what its text is made of"
        private const val CUT = "a top as long as a top is"
        private const val NO_LANGUAGE = "none"

        /** The content type of the scenarios of the manners and its site, naming the works' authors. */
        const val TYPE = "worded"
        const val SITE = "wordeda"
    }
}
