package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.contenttype.StandardNumber
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.laps.Laps
import io.github.vlsergey.recommend4me.manner.TextCounts
import io.github.vlsergey.recommend4me.matrix.GrowingDoubles
import io.github.vlsergey.recommend4me.matrix.GrowingInts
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
import kotlin.math.sqrt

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
 * Of a source, its items' [rows] read of the index, their [sizes] and the normalized authors of every one ([authors]),
 * by their places, and the ids its features are kept by ([facets]).
 */
private class SourceRead(
    val facets: SourceFeatures,
    val rows: ItemRows,
    val sizes: ItemSizes,
    val authors: (Int) -> LongArray,
)

/**
 * The ids the index keeps a source's features by: its languages ([StandardLanguages.KEY]), its tags — those the user
 * ignores left out — and its site's authors, read as the normalized authors they are bound to, of what their texts are
 * made of.
 */
private class SourceFeatures(s: SourceStore) {
    private val site = WordsPerChar.SOURCE + s.id
    private val languageId =
        s.schema.facets
            .firstOrNull { it.standard?.key == StandardLanguages.KEY }
            ?.let { FeatureNames.facetId(s.source, it) }
    private val authorId =
        s.schema.facets.firstOrNull { it.role == FacetRole.AUTHOR }?.let { FeatureNames.facetId(s.source, it) }

    /** Of every facet of the tags, by its id in the index, its key: a tag's feature named by it. */
    private val tags =
        s.schema.facets.filter { it.key in s.tagFacets }.associate { FeatureNames.facetId(s.source, it) to it.key }
    val ids = listOfNotNull(languageId, authorId) + tags.keys

    /** Of the items [rows], by their places, the normalized authors their site's authors are [bound] to, each once. */
    fun authorsOf(rows: ItemRows, bound: Map<String, Long>): (Int) -> LongArray {
        // Of a value of the authors the normalized one, looked up once a value, not once an item
        val authorOf = LongArray(rows.names.size) { -1 }
        rows.names.forEachIndexed { v, name ->
            if (name.substringBefore(':') == authorId) bound[name.substringAfter(':')]?.let { authorOf[v] = it }
        }
        return { i ->
            // Each once, in their order, none boxed: a few of every one of a million items
            val own = rows.values[i]
            val out = LongArray(own.size)
            var n = 0
            for (v in own) {
                val a = authorOf[v]
                if (a >= 0 && !out.holds(0, n, a)) out[n++] = a
            }
            out.copyOf(n)
        }
    }

    /**
     * Of the items [rows], by their places, their features by their numbers in [features]: the site, the languages, the
     * tags — each once —, and what the other texts of their authors are made of, of every text of theirs but the item's
     * work's ([texts], [AuthorTexts]).
     */
    fun of(rows: ItemRows, features: SizeFeatures, texts: (Int) -> DoubleArray?): (Int) -> SizeRow {
        val site = features.id(site)
        val textIds = WordsPerChar.TEXT_FEATURES.map(features::id).toIntArray()
        // A value's feature looked up once a value, not once an item
        val byValue = IntArray(rows.names.size) { -1 }
        rows.names.forEachIndexed { v, name ->
            val id = name.substringBefore(':')
            val key = name.substringAfter(':')
            when (id) {
                languageId -> byValue[v] = features.id(WordsPerChar.LANGUAGE + key)
                else -> tags[id]?.let { byValue[v] = features.id("$it:$key") }
            }
        }
        return { i ->
            // The site's, then every value's feature once, in their order, none boxed
            val own = rows.values[i]
            val features = IntArray(own.size + 1).also { it[0] = site }
            var n = 1
            for (v in own) {
                val f = byValue[v]
                if (f >= 0 && !features.holds(1, n, f)) features[n++] = f
            }
            val named = features.copyOf(n)
            texts(i)?.let { SizeRow(named + textIds, DoubleArray(named.size) { 1.0 } + it) } ?: SizeRow(named, null)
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
        val classes = ArrayList<DoubleArray>()
        val stated = GrowingDoubles()
        for (i in chars.indices) {
            val of = if (chars[i] > 0) classesOf(i) else null
            if (of != null) {
                classes += of
                stated += chars[i]
            }
        }
        return CharRule.of(classes, stated.toArray())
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

    /** What the item [i]'s own text is made of, as counted; none of no text. */
    fun text(i: Int): TextCounts? =
        if (textWords[i] <= 0 || textChars[i] <= 0) null
        else TextCounts.of(textWords[i].toLong(), textChars[i].toLong()) { classes[it][i].toLong() }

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
 * enough data, pass it over"), a source in one pass, of what the model needs alone (owner, 2026-12-02: "read only what
 * is needed"; "remove the authors, replace the histogram with the counters"): every item's numbers — its site's and its
 * texts' — and its features, its site, its languages, its tags and what its normalized authors' other texts are made
 * of, each less its mean over its spread over the examples ([scales]); an item that tells neither number is no example.
 */
internal class SizeExamples(
    val own: List<SizeExample>,
    val across: List<SizeExample>,
    /** How every site that states characters counts them, by the source. */
    val rules: Map<String, CharRule>,
    /** Of every feature of what the authors' other texts are made of, its mean and spread it is put on the scale of. */
    val scales: Map<String, WordsPerChar.Scale>,
) {
    companion object {
        /**
         * The examples of the [type], of its [index]: every step of the reading timed in [laps] (owner, 2026-12-02:
         * what the authors cost of it, what the tags).
         */
        fun read(
            reads: WholeReads,
            type: TypeStore,
            index: ListIndex,
            features: SizeFeatures,
            laps: Laps,
        ): SizeExamples {
            val own = ArrayList<SizeExample>()
            val stated = HashMap<ItemKey, Stated>()
            val rules = HashMap<String, CharRule>()
            val clusters = WorkClusters.of(type.links.groups(reads))
            laps.lap("works of several items")
            val bound = type.sources.associate { s -> s.id to s.authors.bindingsOf(reads, s.id) }
            laps.lap("authors bound", bound.values.sumOf { it.size })
            // Every source's items of the index in one pass of each table: a pass a source walked the whole table
            val numbers = type.sources.associate { it.id to SourceNumbers(it) }
            val facets = type.sources.associate { it.id to SourceFeatures(it) }
            val rows =
                ListFacetValues.everyItemOf(
                    index,
                    type.sources.map { it.id },
                    facets.values.flatMap { it.ids }.distinct(),
                    numbers.values.flatMap { it.ids }.distinct(),
                )
            laps.lap("index", rows.values.sumOf { it.ids.size })
            val read =
                type.sources.associate { s ->
                    val own = rows.getValue(s.id)
                    val sizes = numbers.getValue(s.id).of(own)
                    s.id to
                        SourceRead(
                            facets.getValue(s.id),
                            own,
                            sizes,
                            facets.getValue(s.id).authorsOf(own, bound.getValue(s.id)),
                        )
                }
            // The texts of every author summed of the same items as an item's own work is taken away of
            val texts =
                AuthorTexts.of(
                    read.asSequence().flatMap { (source, r) ->
                        r.rows.ids.indices.asSequence().map { i ->
                            AuthoredText(ItemKey(source, r.rows.ids[i]), r.sizes.text(i), r.authors(i))
                        }
                    },
                    clusters,
                )
            laps.lap("authors' texts")
            type.sources.forEach { s ->
                readSource(s, read.getValue(s.id), texts, features, clusters, own, stated)?.let { rules[s.id] = it }
            }
            laps.lap("examples", own.size)
            val across = ArrayList<SizeExample>()
            clusters.linkedWorks().forEach { members ->
                val of = members.mapNotNull { stated[it] }
                val words = of.maxOfOrNull { it.words } ?: 0.0
                val chars = of.maxOfOrNull { it.chars } ?: 0.0
                if (words > 0 && chars > 0)
                    of.forEach { across += SizeExample(it.features.features, words, chars, it.features.values) }
            }
            val all = own + across
            val scales = WordsPerChar.TEXT_FEATURES.associateWith { scaled(all, features.id(it)) }
            return SizeExamples(own, across, rules, scales)
        }

        /**
         * The values of the feature [feature] of the [examples] less their mean, over their spread, in place — of the
         * scale of a feature a work has or has not, what one penalty of a kind holds alike (2026-12-02: of their own
         * scale, the authors' words to a character of a spread of 0.05, their step of about 1 was held to nought by a
         * penalty of steps of 0.07) —; the mean and the spread.
         */
        private fun scaled(examples: List<SizeExample>, feature: Int): WordsPerChar.Scale {
            val at = IntArray(examples.size) { examples[it].features.indexOf(feature) }
            val had = GrowingInts().also { g -> for (k in examples.indices) if (at[k] >= 0) g += k }.toArray()
            if (had.isEmpty()) return WordsPerChar.Scale(0.0, 1.0)
            val center = had.sumOf { examples[it].values!![at[it]] } / had.size
            val spread = sqrt(had.sumOf { (examples[it].values!![at[it]] - center).let { d -> d * d } } / had.size)
            val scale = WordsPerChar.Scale(center, if (spread > 0) spread else 1.0)
            had.forEach { examples[it].values!![at[it]] = scale.of(examples[it].values!![at[it]]) }
            return scale
        }

        /**
         * Of the source [s], every item of a kept text or of both numbers stated an example of [own], every item of a
         * work of several stating one of them put in [stated]; the rest passed over. How the site counts the
         * characters, its texts' counted so; none of a site that states none.
         */
        private fun readSource(
            s: SourceStore,
            read: SourceRead,
            texts: AuthorTexts,
            features: SizeFeatures,
            clusters: WorkClusters,
            own: MutableList<SizeExample>,
            stated: MutableMap<ItemKey, Stated>,
        ): CharRule? {
            val rows = read.rows
            val sizes = read.sizes
            val featuresOf =
                read.facets.of(rows, features) { i ->
                    texts.of(AuthoredText(ItemKey(s.id, rows.ids[i]), sizes.text(i), read.authors(i)))
                }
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
internal class GivenExamples(private val text: Int, private val both: Int, private val linked: Int) {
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

/** Whether [x] is among the numbers [from] to [until] of the array: a loop over its places, nothing boxed. */
private fun LongArray.holds(from: Int, until: Int, x: Long): Boolean {
    for (k in from until until) if (this[k] == x) return true
    return false
}

/** Whether [x] is among the numbers [from] to [until] of the array: a loop over its places, nothing boxed. */
private fun IntArray.holds(from: Int, until: Int, x: Int): Boolean {
    for (k in from until until) if (this[k] == x) return true
    return false
}
