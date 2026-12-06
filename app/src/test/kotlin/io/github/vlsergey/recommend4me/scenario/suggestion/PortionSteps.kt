package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.matrix.CardSource
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetChain
import io.github.vlsergey.recommend4me.suggestion.FacetFitting
import io.github.vlsergey.recommend4me.suggestion.FacetReading
import io.github.vlsergey.recommend4me.suggestion.FacetScoring
import io.github.vlsergey.recommend4me.suggestion.FacetVocabularies
import io.github.vlsergey.recommend4me.suggestion.SourcePassRead
import io.github.vlsergey.recommend4me.suggestion.TaskPortions
import io.github.vlsergey.recommend4me.suggestion.TypePassRead
import io.github.vlsergey.recommend4me.suggestion.UserWord
import io.github.vlsergey.recommend4me.suggestion.WorkModelValues
import io.github.vlsergey.recommend4me.suggestion.WorkPasses
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.wholly
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.beans.factory.ObjectProvider

/**
 * THE PASS OVER THE FACETS A PORTION AT A TIME (user, 2026-11-17: nothing holds more than ten thousand works): the
 * works of a site cut into portions of a few works give the facets the same value sides, the same models and the same
 * values given every work as read in one portion — of a suggester whose model is sums over every work.
 */
internal class PortionSteps(
    private val stores: Stores,
    private val plugins: Plugins,
    private val chain: FacetChain,
    private val vocabularies: FacetVocabularies,
    private val modelValues: WorkModelValues,
    private val passes: WorkPasses,
    private val cards: ObjectProvider<CardSource>,
    private val lists: ListIndexes,
    private val tasks: Tasks,
) {
    /** What a pass over every facet of the site left: of every facet its basis, its model, the values it gave. */
    private data class Left(
        val bases: Map<String, Long?>,
        val models: Map<String, List<Byte>?>,
        val values: Map<String, Map<Long, Set<String>>>,
    )

    /** Every facet of the site fitted anew and its chances kept, of the works read [most] at a time. */
    private fun pass(source: String, most: Int): Left {
        val store = stores.source(source)!!
        val facets = chain.facetsOf(store)
        val portioned = WorkPasses(stores, plugins, cards, most, lists)
        val fitting = FacetFitting(FacetReading(portioned, chain, vocabularies), FacetScoring(), null)
        val encoder = plugins.textEncoder()!!
        inBackground {
            tasks.run(Task(WholeKind.FIT_FIELD_MODELS, source = store.id), mapOf("asked" to 1), joinAlike = false) {
                reads ->
                // What a pass over the source reads once, as the background's pass reads it
                val once =
                    SourcePassRead(
                        TypePassRead(vocabularies, passes.charactersRead(store), reads),
                        UserWord.of(reads, store),
                    )
                facets.indices.forEach { k ->
                    val suggester = plugins.suggester(store.id, facets[k].key)
                    fitting.fit(store, facets, k, suggester, encoder, once, Instant.now(), { false }, anew = true)
                }
            }
        }
        // The values the models give every work, as the filling of the index makes them of the models kept
        val given = modelValues.of(store, wholly { store.items.keys(it) }.map { it.id })
        return Left(
            facets.associate { it.key to store.suggestions.suggester(it.key)?.basis },
            facets.associate { it.key to store.suggestions.scoring(it.key)?.bytes?.toList() },
            facets
                .filter { it.infer }
                .associate { f ->
                    f.key to given.mapNotNull { (id, of) -> of[f.key]?.let { id to it.toSet() } }.toMap()
                },
        )
    }

    @Then("the fields of {string} fitted anew of its works read {int} at a time are as of its works read whole")
    fun same(source: String, portion: Int) {
        val whole = pass(source, TaskPortions.MOST)
        val cut = pass(source, portion)
        assertTrue(whole.models.values.any { it != null }, "no facet fitted: ${whole.models.keys}")
        assertTrue(whole.values.values.any { it.isNotEmpty() }, "no value given: ${whole.values}")
        assertEquals(whole.bases, cut.bases)
        assertEquals(whole.models, cut.models)
        assertEquals(whole.values, cut.values)
    }

    companion object {
        /** The site of the scenario: its fields learnt by the suggester of counts alone. */
        const val SITE = "portionsite"
    }
}
