package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.api.model.AnsweredFacet
import io.github.vlsergey.recommend4me.api.model.NamedValue
import io.github.vlsergey.recommend4me.api.model.ValueAnswer
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * WHAT THE USER'S ANSWERS MAKE OF A FACET OF A WORK, read of the answers alone — no chance, nothing of the model — for
 * the page to show an answer whole at once: of an answer on the [facet], that facet and its other facet of characters,
 * where the answer takes a character from ([Answering.write]). Of every one, the user's answers on it — who gave each,
 * the marks of a character —, implied tags and hidden values, including characters of the other facet
 * ([UniverseFacet.leftOut]) — as the work read anew shows them.
 */
object AnsweredFacets {

    /** Of an answer on the [facet]: that facet, its other facet of characters, and the facets [also] asked besides. */
    fun of(store: SourceStore, item: Long, facet: String, also: Collection<String> = emptyList()): List<AnsweredFacet> {
        val corrections = store.corrections.facetsOf(item)
        val marks = store.corrections.marks.of(item)
        val shownMarks = CharacterMarking.shown(store, marks)
        val hierarchies = store.hierarchies()
        val said = corrections.filter { it.added }.groupBy({ it.facet }, { it.key.text })
        return (listOfNotNull(facet, UniverseFacet.otherCharacters(facet)) + also).distinct().map { f ->
            val own = corrections.filter { it.facet == f }
            val answered = own.map { it.key }.toSet()
            val hierarchy = hierarchies[f]
            // As the hierarchy reads the answers (TagHierarchy.expand): a tag said not the work's takes every tag
            // under it, a tag said the work's gives it every tag above it
            fun under(key: ValueKey) = key.tag?.let { hierarchy?.descendants(it) }.orEmpty().map(ValueKey::Tag)
            fun above(key: ValueKey) = key.tag?.let { hierarchy?.ancestors(it) }.orEmpty().map(ValueKey::Tag)
            val rejected = own.filter { !it.added }.flatMap { listOf(it.key) + under(it.key) }.toSet()
            val implied =
                own.filter { it.added && it.key !in rejected }.flatMap { above(it.key) }.toSet() - rejected - answered
            val out =
                UniverseFacet.leftOut(f, { said[it].orEmpty() }, { said[it].orEmpty() }).mapNotNullTo(HashSet()) {
                    store.kinds.read(f, it)
                }
            val pairs = store.pairNames(f, answered)
            val names = store.namesOfValues(f, (answered + implied).filter { it.text !in pairs })
            AnsweredFacet(
                facet = f,
                answers =
                    own.map {
                        ValueAnswer(
                            it.key.text,
                            it.key.ref,
                            it.added,
                            pairs[it.key.text]?.name ?: names[it.key] ?: it.name,
                            it.saidBy,
                            pairMembers = pairs[it.key.text]?.members,
                            marks = shownMarks.of(f, it.key.text),
                        )
                    },
                implied = implied.map { NamedValue(it.text, it.ref, names[it] ?: it.text, store.nameKey(f, it)) },
                hidden = ((rejected + out) - answered).map { it.text },
            )
        }
    }
}
