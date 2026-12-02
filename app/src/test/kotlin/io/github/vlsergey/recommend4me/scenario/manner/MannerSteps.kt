package io.github.vlsergey.recommend4me.scenario.manner

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.LanguageShifts
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.manner.LengthSums
import io.github.vlsergey.recommend4me.manner.MannerGroup
import io.github.vlsergey.recommend4me.manner.TypeManners
import io.github.vlsergey.recommend4me.manner.WordLengths
import io.github.vlsergey.recommend4me.manner.WordSums
import io.github.vlsergey.recommend4me.manner.WordTop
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The manners of the works' texts: every work's top of its words kept with its language, the tops of its authors kept
 * on them, the top of the language made of the counts of every work's — and what the model reads of them, the shifts of
 * each from the language's.
 */
class MannerSteps(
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

    /** The number of the work [work] of the site. */
    private fun number(work: String): Long = type.works.worksOf(listOf(key(work))).getValue(key(work))

    /** The normalized author the author [author] of the site is bound to. */
    private fun author(author: String): Long =
        stores.source(SITE)!!.authors.bindingsOf(SITE, listOf(author)).getValue(author)

    /** The kept top of the work [work] of the site. */
    private fun topOf(work: String): WordTop =
        assertNotNull(type.mannerTops.works.of(listOf(number(work)))[number(work)], "the top of $work").top

    /** The work [work] of the site by the [author], in the [language] as the user says, of the chapters [text]. */
    @Given("the work {string} by the author {string} in {string}, its text:")
    fun work(work: String, author: String, language: String, text: String) {
        captures.capturePage(CaptureRequest("https://$SITE.example/work/$work", "$work|$work||A tale||"))
        val id = key(work).id
        val context = contexts.of(SITE)
        context.items.setFacet(id, Books.AUTHOR.key, listOf(FacetValue(author, author)))
        context.items.saveParts(id, text.split("\n\n").mapIndexed { k, t -> PartData("p$k", k, "Chapter $k", t) })
        corrections.correctFacet(SITE, id, FacetCorrection(facet = StandardLanguages.KEY, added = true, key = language))
        background.run()
    }

    /** The text of the work [work] changed to [text]. */
    @When("the text of the work {string} becomes:")
    fun rewritten(work: String, text: String) {
        contexts.of(SITE).items.saveParts(key(work).id, listOf(PartData("p0", 0, "Chapter 0", text)), whole = true)
        background.run()
    }

    @Then("the work {string} has the top of the words of its own text in {string}")
    fun ownTop(work: String, language: String) {
        val kept = assertNotNull(type.mannerTops.works.of(listOf(number(work)))[number(work)])
        assertEquals(language, kept.made.language)
        val texts = stores.source(SITE)!!.parts.contentsOf(listOf(key(work).id)).getValue(key(work).id).map { it.third }
        val made = assertNotNull(WordTop.of(texts))
        assertEquals(made.total, kept.top.total)
        assertContentEquals(made.hashes, kept.top.hashes)
        assertContentEquals(made.counts, kept.top.counts)
    }

    /**
     * The lengths of the words of the work [work]'s top: counted of its text apart — every run of letters, a hyphen or
     * an apostrophe between two of them, by its letters, of 20 or more the last —, the most frequent 255.
     */
    @Then("the work {string} has the lengths of the words of its own text")
    fun ownLengths(work: String) {
        val texts = stores.source(SITE)!!.parts.contentsOf(listOf(key(work).id)).getValue(key(work).id).map { it.third }
        val counts = IntArray(WordLengths.LONGEST)
        texts.forEach { text ->
            WORD.findAll(text).forEach {
                counts[it.value.count(Char::isLetter).coerceAtMost(WordLengths.LONGEST) - 1]++
            }
        }
        val kept = assertNotNull(topOf(work).lengths, "the lengths of $work")
        assertEquals(counts.max(), kept.most)
        val most = counts.max().toDouble()
        assertContentEquals(
            counts.map { Math.round(it / most * WordLengths.MOST).toInt() },
            kept.bytes.map { it.toInt() and 0xFF },
        )
    }

    /** The lengths of the words of the author [author]: of their works' together, on their top and beside it. */
    @Then("the author {string} has the lengths of the words of their works {string}")
    fun authorLengths(author: String, own: String) {
        val id = author(author)
        val sum =
            assertNotNull(
                LengthSums().also { sums -> own.split(", ").forEach { sums.add(topOf(it).lengths!!) } }.lengths()
            )
        val kept = assertNotNull(type.groupTops.lengthsOf(MannerGroup.AUTHOR, listOf(id))[id], "the lengths of $author")
        assertEquals(sum.most, kept.most)
        assertContentEquals(sum.bytes, kept.bytes)
        assertContentEquals(sum.bytes, type.groupTops.of(MannerGroup.AUTHOR, listOf(id)).getValue(id).lengths!!.bytes)
    }

    @Then("the author {string} has the top of the words of their works {string}")
    fun authorTop(author: String, own: String) {
        val kept = assertNotNull(type.groupTops.of(MannerGroup.AUTHOR, listOf(author(author)))[author(author)])
        val sum = WordSums().also { sums -> own.split(", ").forEach { sums.add(topOf(it)) } }.top(WordTop.WORDS)
        assertEquals(sum.total, kept.total)
        assertContentEquals(sum.hashes, kept.hashes)
        assertContentEquals(sum.counts, kept.counts)
    }

    @Then("the language {string} has the top of the words of the works {string}")
    fun languageTop(language: String, own: String) {
        val kept = assertNotNull(type.mannerTops.languages.top(language), "the top of $language")
        val sum = WordSums().also { sums -> own.split(", ").forEach { sums.add(topOf(it)) } }.top(WordTop.WORDS)
        assertEquals(sum.total, kept.total)
        assertContentEquals(sum.hashes, kept.hashes)
        assertContentEquals(sum.counts, kept.counts)
    }

    /** What the model reads of the work [work]: its own top's and its author's shifts from the language's. */
    @Then("the model reads of the work {string} the shifts of its top and of its author's {string} from {string}")
    fun read(work: String, author: String, language: String) {
        val clusters = works.ofKeys(type, listOf(key(work)))
        val blocks =
            TypeManners.of(type, clusters, listOf(key(work)), lists.of(TYPE), LanguageSnapshot.current(type))
                .blocks(key(work))
        val shifts = LanguageShifts(assertNotNull(type.mannerTops.languages.top(language)), TypeManners.WORDS)
        assertContentEquals(shifts.of(topOf(work)), blocks[TypeManners.WORK])
        val authorTop = type.groupTops.of(MannerGroup.AUTHOR, listOf(author(author))).getValue(author(author))
        assertContentEquals(shifts.of(authorTop), blocks[TypeManners.AUTHOR])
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

    @Then("the work {string} has no top")
    fun noTop(work: String) = assertNull(type.mannerTops.works.of(listOf(number(work)))[number(work)])

    companion object {
        /** The content type of the scenarios of the manners and its site, naming the works' authors. */
        const val TYPE = "worded"
        const val SITE = "wordeda"

        /** A word as the manner counts it: a run of letters, a hyphen or an apostrophe between two of them. */
        val WORD = Regex("\\p{L}+(?:[-'’‐‑]\\p{L}+)*")
    }
}
