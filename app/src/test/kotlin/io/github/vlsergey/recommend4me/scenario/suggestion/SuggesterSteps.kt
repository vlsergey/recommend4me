package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.tag.TagRepository
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every suggester installed fitted in turn on the same works of a site, as the user chooses one on the page of the
 * models, and what it offers a work of a value the user answered on.
 */
class SuggesterSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val corrections: CorrectionsController,
    private val models: ModelsController,
    private val suggestions: SuggestionsController,
    private val background: HeldBackground,
) {
    private val facet = Books.TAGS.key

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The keys of the tags the site [source] names [names], by their names. */
    private fun tags(source: String, names: Collection<String>): Map<String, String> =
        stores.type("books")!!.tags.bindingsOf(source, names.toList()).mapValues { TagRepository.key(it.value) }

    /** A work of the site: "<work>|<title>|<tags>|<annotation>[|<pairings>]". */
    private fun capture(source: String, body: String) = siteWorks.sendInOrder(source, body.split('|'))

    /**
     * As the user's tags of a site are: a few tags on many works, most on one or two — of a dictionary of [pool], each
     * work given [each] of them, the likelier the fewer before it (as a tag's rank of how many works have it) —, and
     * every one the user answered on alike on every work, yes of two in three of them; every work its own words, which
     * a model of many weights learns by heart.
     */
    @Given("the site {string} has {int} works of {int} tags each of {int}, the user answering on every one alike")
    fun works(source: String, count: Int, each: Int, pool: Int) {
        val random = Random(SEED)
        // A tag's chance of a work as one over its rank: of the pool's few first many works, of the rest one or two
        val weights = DoubleArray(pool) { 1.0 / (it + 1) }
        val total = weights.sum()
        fun drawn(): Int {
            var left = random.nextDouble() * total
            return weights.indices.first {
                left -= weights[it]
                left <= 0
            }
        }
        val tagsOf = (1..count).associateWith { generateSequence { drawn() }.distinct().take(each).toList() }
        tagsOf.forEach { (k, tags) ->
            val words = (1..WORDS).joinToString(" ") { "w${random.nextInt(VOCABULARY)}" }
            capture(source, "sg$k|Tide $k|${tags.joinToString(",") { "p$it" }}|$words||")
        }
        background.run()
        val keys = tags(source, tagsOf.values.flatten().distinct().map { "p$it" })
        tagsOf.forEach { (k, tags) ->
            val id = idOf(source, "sg$k")
            tags.forEach { t ->
                val yes = t % THIRDS != 0
                corrections.correctFacet(source, id, FacetCorrection(facet, added = yes, key = keys.getValue("p$t")))
            }
        }
    }

    @Given("the site {string} gives one work the tag {string}")
    fun given(source: String, name: String) {
        capture(source, "sgw|A tale of $name|$name|A tale||")
        background.run()
    }

    /**
     * The more candidates "…" of the [facet] of the work offer one named [name], of no chance, with its page in its
     * catalogue to read of it.
     */
    @Then("the more {string} of the work {string} of {string} offer {string}, with its page {string}")
    fun moreWithPage(facet: String, work: String, source: String, name: String, page: String) {
        val more = suggestions.getCandidates(source, idOf(source, work), facet, null, null).body!!
        val one = more.singleOrNull { it.name == name }
        assertTrue(one != null && one.url == page, "$name of $page among $more")
    }

    @Given("the user says the works {int} to {int} of {string} have not the tag {string}")
    fun saidNo(from: Int, to: Int, source: String, name: String) {
        val key = tags(source, listOf(name)).getValue(name)
        (from..to).forEach { k ->
            corrections.correctFacet(source, idOf(source, "sg$k"), FacetCorrection(facet, added = false, key = key))
        }
    }

    /** A work the user said nothing of the value on: one answered on is offered it no more. */
    @Then("every suggester of the tags of {string} offers the work {int} the tag {string} below even odds")
    fun belowEvenOdds(source: String, work: Int, name: String) {
        val key = tags(source, listOf(name)).getValue(name)
        val state = models.listModels("books").body!!.single { it.id == "facet:$source:$facet" }
        val methods = state.methods.orEmpty()
        assertTrue(methods.size >= INSTALLED, "every suggester of the build: $methods")
        try {
            methods.forEach { method ->
                assertEquals(
                    204,
                    models.chooseFacetMethod("books", source, facet, MethodChoice(method)).statusCode.value(),
                )
                background.run()
                val offered = suggestions.getCandidates(source, idOf(source, "sg$work"), facet, ALL, null).body!!
                val chance = offered.singleOrNull { it.key == key }?.chance
                assertTrue(chance == null || chance < EVEN, "$method offers $name at $chance")
            }
        } finally {
            state.method?.let { models.chooseFacetMethod("books", source, facet, MethodChoice(it)) }
            background.run()
        }
    }

    companion object {
        /** The site of this scenario alone: its models of its own works. */
        const val SITE = "suggestsite"

        /** The suggesters of this build: the bilinear one, the nearest neighbours, the naive Bayes. */
        private const val INSTALLED = 3

        /** Every value of the facet offered: no limit of a page. */
        private const val ALL = 10000

        /** Even odds: a value the user only said no to is to be offered below them. */
        private const val EVEN = 0.5

        /** The tags the user says no to: of every three, one. */
        private const val THIRDS = 3

        /** The words of a work's own text, of a vocabulary of [VOCABULARY]. */
        private const val WORDS = 20
        private const val VOCABULARY = 2000

        /** The draws of the works' tags and words: the same every run. */
        private const val SEED = 2026_12_03
    }
}
