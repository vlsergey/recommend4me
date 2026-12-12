package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.java.en.Given
import io.github.vlsergey.recommend4me.SitePlugins.FakeCatalogue.Companion.FIGURES
import io.github.vlsergey.recommend4me.api.model.CharacterAnswer
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.SiteFandomBinding
import io.github.vlsergey.recommend4me.api.model.UniverseAnswer
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.correction.CharacterAnswersController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.correction.UniverseAnswersController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.universe.withUniverses
import kotlin.test.assertNotNull

/**
 * The characters and the universes of a site of its own learnt by the method the application is installed with
 * ([Plugins.DEFAULT_SUGGESTER]), as the user marks its works: every value of its own answers (#152).
 */
class ValueModelSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val universeAnswers: UniverseAnswersController,
    private val characterAnswers: CharacterAnswersController,
    private val models: ModelsController,
    private val universes: UniversesController,
    private val background: HeldBackground,
) {
    private fun idOf(source: String, work: String): Long =
        assertNotNull(stores.source(source)?.items?.idOf(work), "$source has no work $work")

    /** A work's page: no tag, its words, the line naming its characters, its fandom ("<key>:<name>"). */
    private fun capture(source: String, work: String, line: String, fandom: String) {
        val key = fandom.lowercase()
        siteWorks.send(
            source,
            mapOf(
                "work" to work,
                "annotation" to "Words of $key and its people",
                "pairings" to line,
                "fandoms" to "$key:$fandom",
            ),
        )
    }

    /** The facets of the universes of [source] learnt by the method the application is installed with. */
    private fun installedMethod(source: String) {
        FACETS.forEach { facet ->
            models.chooseFacetMethod("books", source, facet, MethodChoice(Plugins.DEFAULT_SUGGESTER))
        }
    }

    /** The universe the site's fandom [fandom] of [source] is bound to, as a value. */
    private fun universeOf(source: String, fandom: String): String {
        val ref = SiteFandomRef(source, fandom.lowercase())
        val id = stores.withUniverses().first().universes.fandoms.sites.fandomOf(ref)
        return FandomRepository.value(assertNotNull(id, "the universe of $source's fandom $fandom"))
    }

    /**
     * The saga of figures added of the catalogue, as the user adds it, and the site's fandom of it bound to it, as the
     * user binds it: its value.
     */
    private fun saga(source: String): String {
        val universe = universes.addUniverse(UniverseRef("fake", FIGURES)).body!!.value
        universes.bindSiteFandom(SiteFandomBinding(source, SAGA.lowercase(), universe))
        return universe
    }

    /** The user says the work [id] of [source] is of the [universe]. */
    private fun ofUniverse(source: String, id: Long, universe: String) {
        universeAnswers.answerUniverse(source, id, UniverseAnswer(added = true, universe = universe.toLong()))
    }

    /**
     * [count] works of the saga of figures, the line of each naming [popular] and one of [more] other people of it
     * ("Figure 1" on), each in turn, their keys of [popular]'s first name, of the site's fandom of the saga, bound to
     * the saga of the catalogue; the user says every work is of the saga, adds to it the characters its line names and
     * says they are all.
     */
    @Given(
        "the site {string} has {int} works of the saga of figures, each line naming {string} and one of {int} more " +
            "of its people, the user adding what every line names, all named"
    )
    fun namedWorks(source: String, count: Int, popular: String, more: Int) {
        installedMethod(source)
        val prefix = popular.substringBefore(' ').lowercase()
        val lines = (1..count).associate { k -> "$prefix$k" to listOf(popular, "Figure ${k % more + 1}") }
        lines.forEach { (work, names) -> capture(source, work, names.joinToString(", "), SAGA) }
        background.run()
        val universe = saga(source)
        lines.forEach { (work, names) ->
            val id = idOf(source, work)
            ofUniverse(source, id, universe)
            names.forEach { name ->
                val answer = CharacterAnswer(UniverseFacets.CHARACTERS, true, name = name)
                characterAnswers.answerCharacter(source, id, answer)
            }
            corrections.completeFacet(source, id, UniverseFacets.CHARACTERS, null)
        }
        background.run()
    }

    /** [count] works of the [fandom], the user saying each is of the universe of its fandom and of no other. */
    @Given("the site {string} has {int} works of the fandom {string}, the user saying each is of its universe alone")
    fun universeWorks(source: String, count: Int, fandom: String) {
        installedMethod(source)
        val works = (1..count).map { "${fandom.lowercase()}$it" }
        works.forEach { capture(source, it, "", fandom) }
        background.run()
        val universe = universeOf(source, fandom)
        works.forEach { work ->
            val id = idOf(source, work)
            ofUniverse(source, id, universe)
            corrections.completeFacet(source, id, UniverseFacets.UNIVERSE, null)
        }
        background.run()
    }

    companion object {
        /** The site of these scenarios alone: its models of its own works. */
        const val SITE = "ownsite"

        /** The site's fandom of the saga of figures. */
        private const val SAGA = "Saga of figures"

        /** The facets of the universes learnt by the method the application is installed with. */
        private val FACETS = listOf(UniverseFacets.UNIVERSE, UniverseFacets.CHARACTERS, UniverseFacets.PAIRINGS)
    }
}
