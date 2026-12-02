package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.author.AuthorRepository
import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.contenttype.StandardNumber
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.MannerGroup
import io.github.vlsergey.recommend4me.manner.WordLengths
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.part.CharClasses
import io.github.vlsergey.recommend4me.part.PartCounts
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.worklist.ItemRows
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndex

/** The number of the source's layer that counts a work's words; null when its site states none. */
internal fun SourceStore.wordsKey() = schema.numbers.firstOrNull { it.standard === StandardNumbers.WORDS }?.key

/** The number of the source's layer that counts a work's characters; null when its site states none. */
internal fun SourceStore.charsKey() = schema.numbers.firstOrNull { it.standard === StandardNumbers.CHARS }?.key

/** Whether a site of the type states a work's size, in words or in characters. */
internal fun TypeStore.hasSizes() = sources.any { it.wordsKey() != null || it.charsKey() != null }

/** What an item of a work of several states of its size alone, one of the two at least, and its features. */
private class Stated(val words: Double, val chars: Double, val features: SizeRow)

/** The ids the index keeps the numbers of a source's sizes by: its site's words and characters, its texts'. */
private class SourceNumbers(s: SourceStore) {
    private fun numberOf(s: SourceStore, standard: StandardNumber) =
        s.schema.numbers.firstOrNull { it.standard === standard }?.let { FeatureNames.numberId(s.source, it) }

    private val wordsId = numberOf(s, StandardNumbers.WORDS)
    private val charsId = numberOf(s, StandardNumbers.CHARS)
    private val classIds = CharClasses.NAMES.indices.map(PartCounts::classId)
    val ids = listOfNotNull(wordsId, charsId, PartCounts.WORDS_ID, PartCounts.CHARS_ID) + classIds

    /** The numbers of the items [rows], by their places; nought of one not known. */
    fun of(rows: ItemRows): ItemSizes {
        val none = DoubleArray(rows.ids.size)
        fun number(id: String?) = id?.let { rows.numbers[it] } ?: none
        return ItemSizes(
            number(PartCounts.WORDS_ID),
            number(PartCounts.CHARS_ID),
            number(wordsId),
            number(charsId),
            classIds.map(::number),
        )
    }
}

/** A work's features by their numbers and their [values] — none: every one of 1 ([SizeExample]). */
private class SizeRow(val features: IntArray, val values: DoubleArray?)

/**
 * What a source's authors tell of a work's size: the normalized author every author of the site is [bound] to, and how
 * long every normalized author's words are ([lengths]), both read whole.
 */
private class Authors(val bound: Map<String, Long>, val lengths: Map<Long, WordLengths>)

/**
 * The ids the index keeps a source's features by: its languages ([StandardLanguages.KEY]) and its site's authors, read
 * as the normalized authors they are bound to, and how long those authors' words are.
 */
private class SourceFeatures(s: SourceStore) {
    private val site = WordsPerChar.SOURCE + s.id
    private val languageId =
        s.schema.facets
            .firstOrNull { it.standard?.key == StandardLanguages.KEY }
            ?.let { FeatureNames.facetId(s.source, it) }
    private val authorId =
        s.schema.facets.firstOrNull { it.role == FacetRole.AUTHOR }?.let { FeatureNames.facetId(s.source, it) }
    val ids = listOfNotNull(languageId, authorId)

    /**
     * Of the items [rows], by their places, their features by their numbers in [features]: the site, the languages, the
     * normalized authors the site's authors are bound to — each once —, and of the authors' lengths of their words the
     * share of every length ([WordsPerChar.lengthsOf]).
     */
    fun of(rows: ItemRows, authors: Authors, features: SizeFeatures): (Int) -> SizeRow {
        val own = features.id(site)
        val lengthIds = IntArray(WordLengths.LONGEST) { features.id(WordsPerChar.lengthName(it)) }
        // A value's feature, and of an author the normalized one, looked up once a value, not once an item
        val byValue = IntArray(rows.names.size) { -1 }
        val authorOf = arrayOfNulls<Long>(rows.names.size)
        rows.names.forEachIndexed { v, name ->
            val key = name.substringAfter(':')
            when (name.substringBefore(':')) {
                languageId -> byValue[v] = features.id(WordsPerChar.LANGUAGE + key)
                authorId ->
                    authors.bound[key]?.let {
                        byValue[v] = features.id(WordsPerChar.AUTHOR + AuthorRepository.key(it))
                        authorOf[v] = it
                    }
            }
        }
        return { i ->
            val values = rows.values[i]
            val named = intArrayOf(own) + values.map { byValue[it] }.filter { it >= 0 }.distinct()
            val ofAuthors = values.asList().mapNotNull { authorOf[it] }.distinct().mapNotNull(authors.lengths::get)
            WordsPerChar.lengthsOf(ofAuthors)?.let { shares ->
                SizeRow(named + lengthIds, DoubleArray(named.size) { 1.0 } + shares)
            } ?: SizeRow(named, null)
        }
    }
}

/** The words and the characters of the items by their places: of their kept texts, and as their site states them. */
private class ItemSizes(
    private val textWords: DoubleArray,
    private val textChars: DoubleArray,
    val words: DoubleArray,
    val chars: DoubleArray,
    /** Of every class of the characters of the texts, its count by the items' places ([CharClasses]). */
    private val classes: List<DoubleArray>,
) {
    /** The classes of the characters of the item [i]'s text; none of no text. */
    fun classesOf(i: Int): DoubleArray? = DoubleArray(classes.size) { classes[it][i] }.takeIf { c -> c.any { it > 0 } }

    /**
     * How the site counts the characters, of the items that tell both its count and our text's classes; none of a site
     * that states no characters, or of no such item.
     */
    fun rule(): CharRule? {
        val of = chars.indices.filter { chars[it] > 0 }.mapNotNull { i -> classesOf(i)?.let { it to chars[i] } }
        return CharRule.of(of.map { it.first }, of.map { it.second })
    }

    /**
     * The two the item [i] tells by itself: of its text — its characters as the site counts them by its [rule], of a
     * site of none as we count them —, else of its site stating both; none of neither.
     */
    fun own(i: Int, rule: CharRule?): Pair<Double, Double>? {
        val counted = rule?.let { r -> classesOf(i)?.let(r::of) }?.takeIf { it > 0 } ?: textChars[i]
        return when {
            textWords[i] > 0 && counted > 0 -> textWords[i] to counted
            words[i] > 0 && chars[i] > 0 -> words[i] to chars[i]
            else -> null
        }
    }

    /** Whether its site states one of the two. */
    fun states(i: Int) = words[i] > 0 || chars[i] > 0
}

/**
 * THE EXAMPLES THE MODEL OF THE WORDS TO A CHARACTER LEARNS OF, every one a site item that tells both:
 * - [own]: its kept text, as counted as it was written ([PartCounts]), else its site stating both;
 * - [across]: of an item of no such numbers that states one of them, the other of the most another item of its work
 *   states — a site may hold a part or another version of it, the caller decides whether to trust it.
 *
 * Read of the index of the list alone (owner, 2026-11-20: "read the works' data of our Lucene index; a work of not
 * enough data, pass it over"), a source in one pass, of what the model needs alone (owner, 2026-12-02: "take only the
 * language and the authors; the tags thrown out of the model; read only what is needed"): every item's numbers — its
 * site's and its texts' — and its features, its site, its languages and its normalized authors; an item that tells
 * neither number is no example.
 */
internal class SizeExamples(
    val own: List<SizeExample>,
    val across: List<SizeExample>,
    /** How every site that states characters counts them, by the source. */
    val rules: Map<String, CharRule>,
) {
    companion object {
        fun read(reads: WholeReads, type: TypeStore, index: ListIndex, features: SizeFeatures): SizeExamples {
            val own = ArrayList<SizeExample>()
            val stated = HashMap<ItemKey, Stated>()
            val rules = HashMap<String, CharRule>()
            val clusters = WorkClusters.of(type.links.groups(reads))
            val lengths = type.groupTops.everyLengths(reads, MannerGroup.AUTHOR)
            type.sources.forEach { s ->
                val authors = Authors(s.authors.bindingsOf(reads, s.id), lengths)
                readSource(s, authors, index, features, clusters, own, stated)?.let { rules[s.id] = it }
            }
            val across = ArrayList<SizeExample>()
            clusters.linkedWorks().forEach { members ->
                val of = members.mapNotNull { stated[it] }
                val words = of.maxOfOrNull { it.words } ?: 0.0
                val chars = of.maxOfOrNull { it.chars } ?: 0.0
                if (words > 0 && chars > 0)
                    of.forEach { across += SizeExample(it.features.features, words, chars, it.features.values) }
            }
            return SizeExamples(own, across, rules)
        }

        /**
         * Of the source [s], every item of a kept text or of both numbers stated an example of [own], every item of a
         * work of several stating one of them put in [stated]; the rest passed over. How the site counts the
         * characters, its texts' counted so; none of a site that states none.
         */
        private fun readSource(
            s: SourceStore,
            authors: Authors,
            index: ListIndex,
            features: SizeFeatures,
            clusters: WorkClusters,
            own: MutableList<SizeExample>,
            stated: MutableMap<ItemKey, Stated>,
        ): CharRule? {
            val numbers = SourceNumbers(s)
            val facets = SourceFeatures(s)
            val rows = ListFacetValues.everyItem(index, s.id, facets.ids, numbers.ids)
            val featuresOf = facets.of(rows, authors, features)
            val sizes = numbers.of(rows)
            val rule = sizes.rule()
            for (i in rows.ids.indices) {
                val known = sizes.own(i, rule)
                if (known != null) {
                    val row = featuresOf(i)
                    own += SizeExample(row.features, known.first, known.second, row.values)
                } else if (sizes.states(i)) {
                    val key = ItemKey(s.id, rows.ids[i])
                    if (clusters.linked(key)) stated[key] = Stated(sizes.words[i], sizes.chars[i], featuresOf(i))
                }
            }
            return rule
        }
    }
}

/**
 * Of the items [keys], how many give the model something to learn of, by why: one with a kept text ([text]), one its
 * site states both of ([both]), one stating one of the two, of a work of several items ([linked]) — the works of the
 * items alone read ([io.github.vlsergey.recommend4me.correction.TypeLinkRepository.groupsOf]).
 */
internal class GivenExamples(val text: Int, val both: Int, val linked: Int) {
    val any: Boolean
        get() = text + both + linked > 0

    override fun toString() = "a kept text $text, both numbers stated $both, one of a work of several items $linked"

    companion object {
        fun of(type: TypeStore, keys: Collection<ItemKey>): GivenExamples {
            val linked = type.links.groupsOf(keys).flatten().toSet()
            var text = 0
            var both = 0
            var ofLinked = 0
            keys.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
                val s = type.source(source) ?: return@forEach
                val words = s.wordsKey()
                val chars = s.charsKey()
                val counted = s.parts.counts.counted(ids).keys
                text += counted.size
                s.items.numbersOf(ids).forEach { (id, own) ->
                    if (id in counted) return@forEach
                    val w = words?.let { own[it] } ?: 0.0
                    val c = chars?.let { own[it] } ?: 0.0
                    if (w > 0 && c > 0) both++ else if ((w > 0 || c > 0) && ItemKey(source, id) in linked) ofLinked++
                }
            }
            return GivenExamples(text, both, ofLinked)
        }
    }
}
