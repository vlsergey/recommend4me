package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.series.ItemSeries
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.worklist.ListIndex

/**
 * THE MANNERS THE MODEL READS OF A WORK, three blocks of its input (owner, 2026-12-01: "the numbers of the TOP 100
 * differences of the work, the author, the series in the order of the top of the language"): of the first [WORDS] words
 * of the top of the work's language, the shift of the work's own top from the language's ([LanguageShifts], [WORK]), of
 * its authors' tops kept on them ([AUTHOR]: of several authors, their sum) and of its series' ([SERIES])
 * ([GroupTopRepository]). A work of no text of its own has its authors' and its series' all the same: what is known of
 * how they write; a work of no language, or of a language of no top yet, none. Read for one operation.
 */
class TypeManners
private constructor(
    private val clusters: WorkClusters,
    /** Of every work read, by the item that names it: its blocks. */
    private val ofWork: Map<ItemKey, Map<String, FloatArray>>,
    /** The tops of the languages the shifts were read of: kept with a model learning of them. */
    private val snapshot: LanguageSnapshot,
) {
    /** The blocks of the manners of the work of the item [key]: none of a work none of whose is known. */
    fun blocks(key: ItemKey): Map<String, FloatArray> = ofWork[clusters.representative(key)].orEmpty()

    /** The [vectors] of the items [keys] with the blocks of the manners of their works. */
    fun with(
        vectors: Map<ItemKey, Map<String, FloatArray>>,
        keys: Collection<ItemKey>,
    ): Map<ItemKey, Map<String, FloatArray>> =
        keys
            .mapNotNull { key ->
                val own = vectors[key].orEmpty() + blocks(key)
                if (own.isEmpty()) null else key to own
            }
            .toMap()

    companion object {
        const val WORK = "manner:work"
        const val AUTHOR = "manner:author"
        const val SERIES = "manner:series"

        /** The words of the top of a language the model reads the differences of (owner, 2026-12-01). */
        const val WORDS = 100

        /**
         * The manners of the works of the items [keys] alone — of a request, of a portion of every work: their tops,
         * their authors' and their series' kept ones, the tops of their languages; their languages, of a work of no
         * top, as the [index] of the list holds them.
         */
        fun of(
            type: TypeStore,
            clusters: WorkClusters,
            keys: Collection<ItemKey>,
            index: ListIndex,
            /** The tops of the languages the shifts are of: of the model scoring, or of now for a model learning. */
            snapshot: LanguageSnapshot,
            /** The site's values of the items read already, by source: not read again. */
            read: Map<String, Map<Long, Map<String, List<String>>>> = emptyMap(),
        ): TypeManners {
            val members = keys.flatMapTo(LinkedHashSet()) { clusters.members(it) }
            val works = members.map(clusters::representative).distinct()
            val authorsOf = HashMap<ItemKey, MutableSet<GroupRef>>()
            MannerGroups.authorsOf(type, members, read).forEach { (item, groups) ->
                authorsOf.getOrPut(clusters.representative(item)) { HashSet() } += groups
            }
            val seriesOf = ItemSeries.of(type, works)
            val authorTops = type.groupTops.of(MannerGroup.AUTHOR, authorsOf.values.flatten().map { it.id })
            val seriesTops = type.groupTops.of(MannerGroup.SERIES, seriesOf.values)
            val numbers = type.works.worksOf(works)
            val tops = type.mannerTops.works.of(numbers.values)
            val own = works.mapNotNull { w -> numbers[w]?.let(tops::get)?.let { w to it } }.toMap()
            val listed = WorkManners.languagesOf(type, index, works.filter { it !in own })
            val languageOf = works.mapNotNull { w -> (own[w]?.made?.language ?: listed[w])?.let { w to it } }.toMap()
            val first =
                languageOf.values.distinct().mapNotNull { l -> snapshot.shifts(l, WORDS)?.let { l to it } }.toMap()
            val ofWork = HashMap<ItemKey, Map<String, FloatArray>>()
            languageOf.forEach { (work, language) ->
                val words = first[language] ?: return@forEach
                val blocks = HashMap<String, FloatArray>()
                own[work]?.let { blocks[WORK] = words.of(it.top) }
                authorsOf[work]
                    ?.mapNotNull { authorTops[it.id] }
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { blocks[AUTHOR] = words.of(sum(it)) }
                seriesOf[work]?.let(seriesTops::get)?.let { blocks[SERIES] = words.of(it) }
                if (blocks.isNotEmpty()) ofWork[work] = blocks
            }
            return TypeManners(clusters, ofWork, snapshot)
        }

        /** The sum of the [tops]: one as it is. */
        private fun sum(tops: List<WordTop>): WordTop =
            tops.singleOrNull() ?: WordSums().also { sums -> tops.forEach { sums.add(it) } }.top()
    }
}
