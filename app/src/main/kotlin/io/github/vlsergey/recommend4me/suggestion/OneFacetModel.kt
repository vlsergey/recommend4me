package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.database.DatabaseRefused
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SourceStore
import org.springframework.stereotype.Component

/**
 * ONE FACET'S MODEL ASKED APART FROM A PASS OF THE CHAIN: everything its suggesters learn from ([task]), its chance of
 * one value for many works ([chancesOfValue]), its weight of every value over the works as a whole ([weights]).
 */
@Component
internal class OneFacetModel(
    private val plugins: Plugins,
    private val chain: FacetChain,
    private val vocabularies: FacetVocabularies,
    private val passes: WorkPasses,
    private val background: Background,
) {
    /**
     * Everything the suggesters of the facet learn from, as a pass fits them: every work answered on, a portion at a
     * time ([FacetPortions]), the facets before it of the values the last pass kept — what a comparison of them fits
     * every one on ([FacetComparisons]); null when the source has no such facet or nothing to read with.
     */
    fun task(reads: WholeReads, store: SourceStore, facetKey: String): TaskPortions? {
        val facets = chain.facetsOf(store)
        val k = facets.indexOfFirst { it.key == facetKey }
        val encoder = plugins.textEncoder()
        if (k < 0 || encoder == null) return null
        val reading = FacetReading(passes, chain, vocabularies, background)
        val said = UserWord.of(reads, store)
        val pass =
            FacetPass(
                store,
                facets[k],
                k,
                encoder,
                SourcePassRead(TypePassRead(vocabularies, passes.charactersRead(store), reads), said),
                reading,
            ) {}
        val counted = pass.counted()
        val side = pass.side(counted.count, said.answers.all)
        return FacetPortions(pass, side, pass.prepared(counted, side))
    }

    /**
     * The model's chance of ONE value [key] of the [facet] for every work of [ids], whatever else it gives them and
     * whether or not the work may have it ([Vocabulary.allowed]) — the works of a pairing's universes ranked by it.
     * Made now as [FacetChain.chances] are, none kept, nothing waited for, a portion of the works at a time; a work the
     * facet's model does not score, or a value it does not know, has none.
     */
    fun chancesOfValue(store: SourceStore, ids: Collection<Long>, facet: String, key: String): Map<Long, Double> {
        val out = HashMap<Long, Double>()
        ids.distinct().chunked(TaskPortions.MOST).forEach { portion ->
            val scored = scoredOf(store, portion, facet)
            val v = scored?.data?.values?.indexOf(key) ?: -1
            if (scored != null && v >= 0) out += chancesOf(scored, portion, v) else scored?.scores?.close()
        }
        return out
    }

    /**
     * The [facet]'s chances of the works [ids] by the model kept, the facets before it in the chain made of them first;
     * null when the source has no such facet, it was never fitted, or there is nothing to read with.
     */
    private fun scoredOf(store: SourceStore, ids: Collection<Long>, facet: String): FacetChain.Scored? {
        val facets = chain.facetsOf(store)
        val k = facets.indexOfFirst { it.key == facet }
        val suggester = plugins.suggester(store.id, facet)
        val encoder = plugins.textEncoder()
        val model = if (k < 0 || suggester == null) null else FacetChain.Model.read(store, facets[k], suggester)
        if (model == null || encoder == null) return null
        val preceding = chain.preload(store, k, facets[k])
        return passes.worksRead(store, encoder, ids).use { read ->
            val lines = preceding.lines(store, read)
            val made = chain.before(store, encoder, read, preceding, lines)
            chain.scored(store, model, encoder, read, made, lines)
        }
    }

    /**
     * The scores of the value [v] of every work of [ids] among the works [scored], a chunk of them at a time, the
     * database refused; the scores closed after.
     */
    private fun chancesOf(scored: FacetChain.Scored, ids: Collection<Long>, v: Int): Map<Long, Double> =
        DatabaseRefused.during("the chances of one value of ${scored.data.ids.size} works") {
            scored.scores.use { scores ->
                val out = HashMap<Long, Double>()
                val asked = ids.toHashSet()
                // A work none of whose texts is encoded yet has none ([FacetData.judged])
                scored.data.ids.indices
                    .filter { scored.data.ids[it] in asked && scored.data.judged[it] }
                    .chunked(CHUNK)
                    .forEach { chunk ->
                        val rows = scores.of(chunk.toIntArray())
                        chunk.forEachIndexed { j, i -> out[scored.data.ids[i]] = rows[j][v].toDouble() }
                    }
                out
            }
        }

    /**
     * The model's weight of every value of the [facet] over the works as a whole ([FacetSuggester.weights]): of the
     * scoring kept alone, no work read — the values the model knows, the likelier the larger. Null when the facet was
     * never fitted, or its suggester tells none.
     */
    fun weights(store: SourceStore, facet: String): Map<String, Double>? {
        val kept = store.suggestions.scoring(facet) ?: return null
        val weights =
            plugins
                .suggester(store.id, facet)
                ?.takeIf { it.id == kept.suggester }
                ?.weights(kept.bytes)
                ?.takeIf { it.size == kept.values.size }
        return weights?.let { w -> kept.values.indices.associate { kept.values[it] to w[it] } }
    }

    companion object {
        /** Items scored at once: memory, not meaning. */
        private const val CHUNK = 2_000
    }
}
