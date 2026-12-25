package io.github.vlsergey.recommend4me.scenario.manner

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.manner.MannerGroup
import io.github.vlsergey.recommend4me.manner.TypeManners
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.TasksController
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The works whose texts' manners are compared and read: each by its authors, in its language as the user says it, of
 * its chapters as the site gives them; and what the model of the grades reads of their manners — the shifts of the
 * work's top of its words and its authors' from the language's — as the explanation of a work's grade tells.
 */
class MannerSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val items: ItemsController,
    private val background: HeldBackground,
    private val tasks: TasksController,
) {
    /** The item of the work [work] of the site. */
    private fun key(work: String) = ItemKey(SITE, stores.source(SITE)!!.items.idOf(work) ?: error("No work $work"))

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
     * The work [work] of the site by the [author], of no language known — none said, none the model gave —, of [text]:
     * a language the model of the languages, fitted on the works of the site's languages, gives it the user says it is
     * not in, as the user would.
     */
    @Given("the work {string} by the author {string} of no language known, its text:")
    fun unknownLanguage(work: String, author: String, text: String) {
        written(work, listOf(author), null, text)
        val id = key(work).id
        val given = items.getItemFacets(SITE, id).body!!.find { it.facet == StandardLanguages.KEY }
        given?.propertyValues.orEmpty().forEach {
            corrections.correctFacet(
                SITE,
                id,
                FacetCorrection(facet = StandardLanguages.KEY, added = false, key = it.key),
            )
        }
        background.run()
    }

    /**
     * The work [work] of the site by the [authors], in the [language] as the user says, of the chapters [text]: its
     * page and the page of its chapters as the site gives them.
     */
    private fun written(work: String, authors: List<String>, language: String?, text: String) {
        val named = authors.joinToString(",") { "$it:$it" }
        siteWorks.send(SITE, mapOf("work" to work, "title" to work, "annotation" to "A tale", "authors" to named))
        siteWorks.sendChapters(
            SITE,
            work,
            text.split("\n\n").mapIndexed { k, t -> PartData("p$k", k, "Chapter $k", t) },
        )
        val id = key(work).id
        if (language != null)
            corrections.correctFacet(
                SITE,
                id,
                FacetCorrection(facet = StandardLanguages.KEY, added = true, key = language),
            )
        background.run()
    }

    /**
     * The explanation of the work's expected grade tells what its own manner and its authors' move it by: the shifts of
     * their tops from the language's, read by the model.
     */
    @Then("the explanation of the work {string} of {string} tells what its manner and its authors' move it by")
    fun explained(work: String, source: String) {
        val id = stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")
        val features = items.getItemPrediction(source, id).body!!.explanation.flatMap { it.features }
        listOf(TypeManners.WORK, TypeManners.AUTHOR).forEach { manner ->
            val feature =
                features.singleOrNull { it.feature == manner } ?: error("$manner among ${features.map { it.feature }}")
            assertTrue(feature.present, "$feature")
        }
    }

    @When("the user leaves the worded work {string} outside the series")
    fun leaveSeries(work: String) {
        val type = requireNotNull(stores.type(TYPE))
        type.seriesGroups.leave(type.works.worksOf(listOf(key(work))).values)
        background.run()
    }

    private lateinit var beforeLanguage: Map<TaskKind, OffsetDateTime>

    private fun lastRuns() =
        tasks
            .listTasks()
            .body!!
            .rows
            .filter {
                it.last != null && (it.type == TYPE || it.what == TaskKind.MAKE_AUTHOR_MANNERS)
            }
            .associate { it.what to it.last!!.ended }

    @When("the user sets the language of the worded work {string} to {string}")
    fun language(work: String, language: String) {
        beforeLanguage = lastRuns()
        corrections.correctFacet(
            SITE,
            key(work).id,
            FacetCorrection(facet = StandardLanguages.KEY, added = true, key = language),
        )
        background.run()
    }

    @Then("only the work and language statistics ran again on the tasks page")
    fun languageRuns() {
        val after = lastRuns()
        for (kind in listOf(TaskKind.MAKE_WORK_MANNERS, TaskKind.MAKE_LANGUAGE_TOPS)) assertNotEquals(
            beforeLanguage.getValue(kind),
            after.getValue(kind),
            kind.value,
        )
        for (kind in listOf(TaskKind.MAKE_AUTHOR_MANNERS, TaskKind.MAKE_SERIES_MANNERS)) assertEquals(
            beforeLanguage.getValue(kind),
            after.getValue(kind),
            kind.value,
        )
    }

    @Then("work {string} in {string} has {long} words, its author {string} has {long} and its series has {long}")
    fun words(work: String, language: String, words: Long, author: String, byAuthor: Long, inSeries: Long) {
        val type = requireNotNull(stores.type(TYPE))
        val item = key(work)
        val kept = type.mannerTops.items.of(listOf(item)).getValue(item)
        assertEquals(language, kept.language)
        assertEquals(words, kept.top.total)
        val writer = type.authors.bindingsOf(SITE, listOf(author)).getValue(author)
        val series = type.series.ofWorks(type.works.worksOf(listOf(item)).values).values.single()
        assertEquals(byAuthor, type.groupTops.of(MannerGroup.AUTHOR, listOf(writer))[writer]?.total)
        assertEquals(inSeries, type.groupTops.of(MannerGroup.SERIES, listOf(series))[series]?.total)
    }

    companion object {
        /** The content type of the scenarios of the manners and its site, naming the works' authors. */
        const val TYPE = "worded"
        const val SITE = "wordeda"
    }
}
