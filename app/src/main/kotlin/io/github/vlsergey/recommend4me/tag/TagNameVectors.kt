package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.textvector.PhraseVectors
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(TagNameVectors::class.java)

/**
 * THE VECTORS OF THE NAMES OF THE TAGS of [scope] by [encoder], of one making: of every name of a tag, its sites' tags'
 * — those the sources keep of short texts ([phrases]), the ones not kept encoded now — and its entries', every
 * language's, encoded here; and the names themselves ([names]), what their pieces are read of
 * ([io.github.vlsergey.recommend4me.tagtext.TextTags]). Kept nowhere: [TagVectors] keeps what it gives.
 */
class TagNameVectors(
    private val scope: TagScope,
    private val encoder: TextEncoder,
    private val normalization: TagNormalization,
    private val phrases: PhraseVectors,
) {

    /** The vectors of every name of the tags [missing], by tag; a tag of no name has none. */
    fun of(missing: Set<Long>): Map<Long, List<FloatArray>> {
        val ofTag = HashMap<Long, MutableList<FloatArray>>()
        siteNames(missing).forEach { (s, names) ->
            val vectors = phrases.of(s, names.values.flatten().distinct())
            names.forEach { (tag, own) ->
                own.forEach { n -> vectors[n]?.let { ofTag.getOrPut(tag) { ArrayList() } += it } }
            }
        }
        val entries = entryNames(missing)
        val encoded = encode(entries.values.flatten().distinct())
        entries.forEach { (tag, names) ->
            names.forEach { name -> encoded[name]?.let { ofTag.getOrPut(tag) { ArrayList() } += it } }
        }
        return ofTag
    }

    /**
     * Every name of the tags [missing] — its sites' tags' and its entries' — by tag, each once; a tag of none left out.
     */
    fun names(missing: Set<Long>): Map<Long, List<String>> {
        val out = HashMap<Long, MutableSet<String>>()
        siteNames(missing).values.forEach { names ->
            names.forEach { (tag, own) -> out.getOrPut(tag) { LinkedHashSet() } += own }
        }
        entryNames(missing).forEach { (tag, own) -> out.getOrPut(tag) { LinkedHashSet() } += own }
        return out.mapValues { it.value.toList() }
    }

    /**
     * Of every source, the names of its sites' tags bound to the tags [missing], by tag: the sites' tags bound to them
     * by the index of the bindings, their names by their keys.
     */
    private fun siteNames(missing: Set<Long>): Map<SourceStore, Map<Long, List<String>>> {
        val sites = scope.tags.stats.siteTags(Which.of(missing)).associate { it.site to it.normalized }
        return scope.sources
            .mapNotNull { s ->
                val siteFacet = normalization.siteFacetOf(s, scope.facet)
                val own = sites.filterKeys { it.source == s.id }
                if (siteFacet == null || own.isEmpty()) return@mapNotNull null
                val names = s.names(siteFacet, own.keys.map { it.tag })
                val written =
                    own.keys.associateWith { (names[it.tag] ?: it.tag).trim() }.filterValues { it.isNotEmpty() }
                s to written.entries.groupBy({ own.getValue(it.key) }, { it.value }).mapValues { it.value.distinct() }
            }
            .toMap()
    }

    /** The names of the entries the tags [missing] are bound to, every language's, by tag: no site's. */
    private fun entryNames(missing: Set<Long>): Map<Long, List<String>> {
        val bound = scope.tags.entries.entriesOfTags(Which.of(missing))
        val kept = scope.tags.entries.keptEntries(Which.of(bound.values.flatten().toSet()))
        return bound.mapValues { (_, refs) ->
            refs.flatMap { kept[it]?.let { e -> e.labels.values + e.aliases.values.flatten() }.orEmpty() }.distinct()
        }
    }

    private fun encode(texts: List<String>): Map<String, FloatArray> {
        val out = HashMap<String, FloatArray>()
        val progress =
            LoggedProgress(log, "the names of the catalogues' entries of the tags encoded", texts.size.toLong())
        texts.chunked(ENCODED_AT_ONCE).forEach { chunk ->
            chunk.zip(encoder.encode(chunk)).forEach { (text, v) -> v?.let { out[text] = it } }
            progress.advance(chunk.size.toLong())
        }
        progress.endedIfLong()
        return out
    }

    private companion object {
        /** Names encoded at once. */
        const val ENCODED_AT_ONCE = 500
    }
}
