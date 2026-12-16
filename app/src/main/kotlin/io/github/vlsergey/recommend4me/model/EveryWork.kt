package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.api.model.TaskStep
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemKeys
import io.github.vlsergey.recommend4me.laps.Laps
import io.github.vlsergey.recommend4me.likeness.Likenesses
import io.github.vlsergey.recommend4me.likeness.TypeLikeness
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.manner.TypeManners
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.series.ItemSeries
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.work.Works
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListModelValues
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(EveryWork::class.java)

/**
 * EVERY WORK OF A CONTENT TYPE READ AS THE MODEL READS IT, NEVER ALL AT ONCE: a type of a million works — ficbook's
 * dump — held whole was more than the memory (2026-11-17). The expectations of the works read the works of the items
 * they are given, a thousand at a time ([ofKeys], [WorkPredictions]); a training reads the works it learns of alone
 * ([training]) with the average work as the last pass counted it and kept ([AverageWorkRepository]) — of the graded
 * works alone when none is kept ([averageOf]), nothing of a work kept once counted.
 */
@Component
class EveryWork(
    private val reader: CatalogueReader,
    private val plugins: Plugins,
    private val works: Works,
    private val likenesses: Likenesses,
    private val tasks: Tasks,
    private val lists: ListIndexes,
) {

    /**
     * What a training of the [type] learns of: the works graded or marked of interest, each with all its items, as
     * [CatalogueReader.gradedWorks] reads them, with the average work kept ([averageOf]) and the likeness to the marks
     * made anew for the training ([withLikeness]) or as kept.
     */
    fun training(type: TypeStore, withLikeness: Boolean = true): Catalogue {
        val average = averageOf(type)
        tasks.progress(0.0, TaskStep.READ_GRADED)
        val interest = interestOf(type)
        return reader.gradedWorks(type, average.averages, interest.keys, ratingsOf(type), interest) { graded ->
            if (withLikeness) likenesses.forTraining(type, average.pictureCenter, graded) else likenesses.stored(type)
        }
    }

    /**
     * The average work of the [type] as the last pass of the expectations counted it, of the vectors as they are made
     * now ([AverageWork.basis]); when none is kept — the first training, the encoders changed — of the graded works
     * alone ([gradedAverage]): the pass the training begins counts every work's and keeps it ([WorkPredictions]).
     */
    fun averageOf(type: TypeStore): AverageWork =
        type.averageWork.load(AverageWork.basis(plugins, type)) ?: gradedAverage(type)

    /**
     * The average work of the graded works of the [type] alone, as the pass of the expectations counts them
     * ([WorkPredictions]): never counted of every work inside a training (owner, 2026-11-19: the training of the grades
     * ran for hours, a million and a half works read a portion at a time, begun anew at every start of the
     * application).
     */
    private fun gradedAverage(type: TypeStore): AverageWork {
        tasks.progress(0.0, TaskStep.AVERAGE)
        val started = System.currentTimeMillis()
        val count = AverageCount(plugins.textEncoder(), plugins.imageEncoder(), type.setDirections.ids())
        val rated = ratingsOf(type)
        val clusters = works.ofKeys(type, rated.map { it.key })
        val graded = rated.map { clusters.representative(it.key) }.distinct()
        // Of the tops of the languages as they are now: the average a model learning now reads
        ofKeys(type, likenesses.stored(type), graded, LanguageSnapshot.current(type), count) { read ->
            count.addAll(read)
            // Their vectors read as a scoring reads them: told to the count as they are
            read.catalogue.vectorsOfMany(read.catalogue.items.map { it.key })
        }
        return count.made().also {
            log.info(
                "{}: no average work kept, counted of {} graded works in {} ms",
                type.id,
                graded.size,
                System.currentTimeMillis() - started,
            )
        }
    }

    /**
     * The works of the items [keys] of the [type] — of several sources, each with all its items — handed to [action] as
     * one portion of every source, the values the models give its items made with it ([WorkPortion.given]): what of
     * [kept], those the index of the list keeps ([ListModelValues]), no model run: what the expectations of the works
     * score ([WorkPredictions]). The likeness to the marks by [likeness], [seen] told of every vector read.
     */
    internal fun ofKeys(
        type: TypeStore,
        likeness: TypeLikeness,
        keys: Collection<ItemKey>,
        /** The tops of the languages the manners are read by: of the model the portions are scored by. */
        languages: LanguageSnapshot,
        seen: VectorSeen? = null,
        kept: Boolean = false,
        action: (WorkPortion) -> Unit,
    ) {
        // One portion of every source: a portion a source read, scored and wrote every one of them as often as the
        // sources are (2026-12-07: of the 17 sites of the tests' books, the reads of the index a sixth of their time)
        val heads =
            keys.groupBy({ it.source }, { it.id }).flatMap { (source, ids) ->
                type.source(source)?.items?.keysOf(ids)?.map { ItemKey(source, it.id) to it }.orEmpty()
            }
        Pass(type, likeness, languages, seen, kept).portion(heads.toMap())?.let(action)
    }

    /** One reading of the works of a [type] by their keys: what every portion of it reads alike, read once. */
    private inner class Pass(
        private val type: TypeStore,
        private val likeness: TypeLikeness,
        private val languages: LanguageSnapshot,
        private val seen: VectorSeen?,
        /** The values the models gave the items as the index of the list keeps them: no model run. */
        private val kept: Boolean,
    ) {
        private val index = lists.of(type.id)
        private val severalSources = type.sources.size > 1
        private val ratings = ratingsOf(type)
        private val interest = interestOf(type)
        private val none = Averages(emptyMap(), emptyMap())

        /**
         * The works the items [heads] name, each with all its items; null when they name none — every one of a work of
         * several named by an item not among them.
         */
        fun portion(heads: Map<ItemKey, ItemKeys>): WorkPortion? {
            // Which items are one work, of the portion's works alone: never every work of several of the type
            val clusters = works.ofKeys(type, heads.keys)
            val named = heads.keys.filter { clusters.representative(it) == it }
            if (named.isEmpty()) return null
            val laps = Laps()
            val members = named.flatMap(clusters::members)
            val idsOf = members.groupBy({ it.source }, { it.id })
            // The series of the portion's works alone, by their keys: not every series of the type a portion
            // (2026-11-20,
            // a pass over the 1.4 million works of ficbook read them some 1400 times)
            val series = ItemSeries.of(type, members)
            // The site's values of the portion read once, for the works and their manners alike
            val values =
                idsOf
                    .mapNotNull { (source, ids) -> type.source(source)?.let { source to it.items.facetsOf(ids) } }
                    .toMap()
            laps.lap("values", members.size)
            val given = HashMap<ItemKey, Map<String, List<ValueKey>>>()
            val items = idsOf.flatMap { (source, ids) ->
                val of = type.source(source) ?: return@flatMap emptyList()
                // The items of the works of several not among the portion's, read by their ids
                val known = ids.mapNotNull { heads[ItemKey(source, it)] }.takeIf { it.size == ids.size }
                val read = values[source]
                val told = HashMap<Long, Map<String, List<ValueKey>>>()
                reader
                    .readItems(
                        of,
                        severalSources,
                        series,
                        known ?: of.items.keysOf(ids),
                        laps.within("$source:"),
                        read,
                        kept = if (kept) index.written { ListModelValues.of(it, of, ids) } else null,
                        given = told,
                    )
                    .also { told.forEach { (id, v) -> given[ItemKey(source, id)] = v } }
            }
            laps.restart()
            val manners = TypeManners.of(type, clusters, members, index, languages, values)
            laps.lap("manners")
            // The vectors of the works of several items read now: a work's are made of all of its items'
            val linked = members.filter(clusters::linked)
            val read = manners.with(reader.vectorsOfMany(type, linked, seen), linked)
            val catalogue =
                reader.catalogue(
                    type,
                    items,
                    ratings,
                    read,
                    likeness,
                    interest,
                    none,
                    clusters,
                    languages,
                    manners,
                    seen,
                    sets = true,
                )
            laps.lap("works of several", linked.size)
            log.info("{}: a portion of {} works read in ms: {}", type.id, catalogue.items.size, laps)
            return WorkPortion(catalogue, items.associateBy { it.key }, manners, given)
        }
    }
}

/**
 * A PORTION OF THE WORKS of a content type as [EveryWork] reads them: the works' [catalogue], each item of them as read
 * of its own site ([own]), the manners of the works, and of every item the values the models gave it beyond its site's
 * own as they were made for the portion ([given]: what the index of the list keeps of it).
 */
class WorkPortion(
    val catalogue: Catalogue,
    val own: Map<ItemKey, CatalogueItem>,
    val manners: TypeManners,
    private val given: Map<ItemKey, Map<String, List<ValueKey>>>,
)
