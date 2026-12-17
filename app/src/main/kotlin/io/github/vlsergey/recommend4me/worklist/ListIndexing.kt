package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SiteItemRemoveEvent
import io.github.vlsergey.recommend4me.model.KeptModels
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.work.Works
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(ListIndexing::class.java)

/**
 * The documents of works of the [type] written anew: the [stages] of what changed look again ([StagePortions.written]),
 * and what reads the documents of the [items] made anew finds them there.
 */
data class WorkDocumentWriteEvent(val type: String, val stages: Set<WorkStage>, val items: List<ItemKey>)

/**
 * THE INDEX OF THE LIST KEPT IN STEP WITH THE DATABASES ([ListIndex]), in the queue of the computations — a work of
 * every source, after a quiet — by the dates of the items themselves (owner, 2026-12-15: "there must be no tasks of
 * several anchors; make it dates by the model of the data too"): of a source the items waiting to be written — changed
 * after it wrote them, never written, or asked to be written anew of what their works or the dictionaries changed
 * ([ListRelisting]) —, the one waiting longest first, with every item of their works ([ListChanges]), a portion a turn,
 * read and compared with their documents as written: those not alike made anew ([sameAs]) with their stages and the
 * dates of what they made as written — a stage takes the work again by the date of what it reads ([StagePortions]); a
 * document other than written with its dates alike by what is drafted of it — a dictionary its values are drafted by —
 * dated so ([WorkDatum.ITEM_OTHER_FIELDS]). The items taken are dated written of what they were as the portion was
 * read, once it is committed: a change of them meanwhile makes them wait again, and a stop between the two writes the
 * portion again. The documents of the items removed from the library taken out by their keys, kept in the queue as they
 * went ([removed]); the stages over the works told what changed ([WorkDocumentWriteEvent]).
 */
@Component
class ListIndexing(
    private val stores: Stores,
    private val works: Works,
    private val tasks: Tasks,
    private val indexes: ListIndexes,
    private val portions: StagePortions,
    private val events: ApplicationEventPublisher,
    private val kept: KeptModels,
) {
    /**
     * The progress of the writing under way of every source told in the log (owner, 2026-12-01): what the writing
     * itself tells as it goes, never read to answer a request.
     */
    private val progresses = ConcurrentHashMap<String, LoggedProgress>()

    /**
     * The [datum] of the items [ids] of the source [s] changed: dated
     * ([io.github.vlsergey.recommend4me.item.ItemChanges]), the writing planned for the [reason] the interface words.
     */
    fun itemsChanged(s: SourceStore, ids: Collection<Long>, datum: WorkDatum, reason: String) {
        if (ids.isEmpty()) return
        s.changes.changed(ids, datum, Instant.now())
        plan(s.id, reason)
    }

    /** The writing of what waits of the source [sourceId] planned, for the [reason]. */
    fun plan(sourceId: String, reason: String) {
        val typeId = stores.typeOf(sourceId).id
        // An index never made — an empty list — goes ahead of the background's works; else of the priority of what
        // planned it, the user's of the user's word ([ListRelisting])
        tasks.plan(
            Task(WORK, source = sourceId),
            Instant.now().plusSeconds(QUIET_SECONDS),
            reason,
            priority = TaskPriority.USER.takeIf { never(typeId) },
        ) {
            if (write(sourceId)) tasks.again(MORE)
        }
    }

    /** Whether the list of the content type [typeId] is empty: its index holds no row, never written or made anew. */
    private fun never(typeId: String): Boolean = !indexes.of(typeId).searching { it.fetchExists(ITEM) }

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(WORK) { left, reason -> left.work.source?.let { plan(it, reason) } }
    }

    /**
     * The next portion of what waits of the source [sourceId] written to the index of the list of its type, committed,
     * the items taken dated written: whether more is left.
     */
    private fun write(sourceId: String): Boolean {
        val s = stores.source(sourceId) ?: return false
        val type = stores.typeOf(sourceId)
        val started = Instant.now()
        val index = indexes.of(type.id)
        index.keepSources(type.sources.mapTo(HashSet()) { it.id })
        // A writing is many turns of the queue, a portion each: its progress told of them all, from its first portion,
        // what is left of it counted only as it goes past its first portion — most writings are done in one
        val progress =
            progresses.computeIfAbsent(sourceId) {
                LoggedProgress(log, "$sourceId: the items written to the index of the list") {
                    s.changes.waitingCount()
                }
            }
        // The works of several items of the portion's items alone, by their keys: not every work of several of the type
        // grouped of every binding, a second of every portion however few its items (2026-11-23)
        val portion = ListChanges.next(s, { works.ofKeys(type, it) }, PORTION)
        val named = portion.named
        val clusters = works.ofKeys(type, named.flatMap { (source, ids) -> ids.map { ItemKey(source, it) } })
        val gathered = System.currentTimeMillis()
        val changed = HashSet<WorkDatum>()
        val made = ArrayList<ItemKey>()
        // Where the model of interest places the neutral, read once for the portion
        val neutral = kept.neutral(type)
        named.forEach { (namedSource, ids) ->
            type.source(namedSource)?.let { n ->
                ids.chunked(PORTION).forEach { chunk ->
                    index.written { writeNamed(n, chunk.toSet(), index, clusters, neutral, changed, made) }
                }
            }
        }
        // The documents of the items removed, journaled as they went ([RemovedItems])
        val removed = s.removedItems.unlisting(PORTION)
        val gone = removed.map { ItemKey(sourceId, it) }
        if (gone.isNotEmpty()) index.replace(emptyList(), gone)
        val replaced = System.currentTimeMillis()
        val due = portions.written(changed)
        index.commit()
        s.changes.listed(portion.taken, started)
        s.removedItems.unlisted(removed, started)
        val committed = System.currentTimeMillis()
        if (due.isNotEmpty() || made.isNotEmpty()) events.publishEvent(WorkDocumentWriteEvent(type.id, due, made))
        tasks.running?.let { run ->
            run.result(TaskResultKey.COMPARED, named.values.sumOf { it.size }.toLong())
            run.result(TaskResultKey.REWRITTEN, made.size.toLong())
            run.result(TaskResultKey.REMOVED, gone.size.toLong())
        }
        log.info(
            "{}: the index of the list written in {} ms: {} items made anew, {} gone{} — read {}, read and replaced " +
                "{}, committed {}",
            sourceId,
            committed - started.toEpochMilli(),
            made.size,
            gone,
            if (portion.more) ", more left" else "",
            gathered - started.toEpochMilli(),
            replaced - gathered,
            committed - replaced,
        )
        progress.advance(portion.taken.size.toLong())
        if (!portion.more) progresses.remove(sourceId)?.endedIfLong()
        return portion.more || removed.size == PORTION
    }

    /** A site's item removed from the library: its document taken out of the list, as the removal journaled it. */
    @EventListener fun removed(event: SiteItemRemoveEvent) = plan(event.source, "removal")

    /**
     * The documents of the items [ids] of the source [s] made anew where they are not alike as written ([sameAs]), with
     * the stages of the tasks over their works and the dates of what they made as written — a stage takes the work
     * again by the date of what it reads ([StagePortions]) —, those of the items gone removed: the values the models
     * gave them and their predictions as the index kept them; the kinds of data whose dates changed kept in [changed].
     * A document other than written with every outer date alike: of what is drafted of it changed — a dictionary its
     * values are drafted by —, its item dated so ([WorkDatum.ITEM_OTHER_FIELDS]); of what the documents held not before
     * alone, written as it is, nothing to be done again of it. Their keys added to [made].
     */
    private fun writeNamed(
        s: SourceStore,
        ids: Set<Long>,
        index: ListIndex,
        clusters: WorkClusters,
        neutral: Double?,
        changed: MutableSet<WorkDatum>,
        made: MutableList<ItemKey>,
    ) {
        val (predicted, written) = index.written { ListPredictions.of(it, s.id, ids) to ListKeptRows.of(it, s.id, ids) }
        val rows =
            ListRows.read(
                s,
                ids,
                clusters,
                index.written { ListModelValues.of(it, s, ids) },
                predicted,
                neutral,
            )
        val found = rows.mapTo(HashSet()) { it.key.id }
        val filters = ListRows.filterIds(s)
        val drafted = HashSet<Long>()
        val other = rows.mapNotNull { r ->
            val before = written[r.key.id]
            when {
                before == null -> r.also { changed += it.changedOf(null) }
                r.sameAs(before) -> null
                r.datedOtherThan(before) -> r.over(before).also { changed += it.changedOf(before) }
                r.draftedOtherThan(before, filters) -> r.over(before).also { drafted += it.key.id }
                else -> r.over(before)
            }
        }
        // Other than written with every date the databases keep alike: of what is drafted of it, its item dated so
        // To the microsecond both databases keep: the date written to each is the same, and compared alike
        val now = Instant.now().truncatedTo(ChronoUnit.MICROS)
        if (drafted.isNotEmpty()) {
            s.changes.changed(drafted, WorkDatum.ITEM_OTHER_FIELDS, now)
            changed += WorkDatum.ITEM_OTHER_FIELDS
        }
        index.replace(
            other.map { if (it.key.id in drafted) it.dated(WorkDatum.ITEM_OTHER_FIELDS, now) else it },
            ids.filter { it !in found }.map { ItemKey(s.id, it) },
        )
        other.mapTo(made) { it.key }
    }

    companion object {
        /** The work of the queue writing a source's items to the index of its type's list. */
        private val WORK = KeyedKind.WRITE_LIST_INDEX

        /** The documents a writing reads and replaces at a time: the memory of a writing of many, not a meaning. */
        private const val PORTION = 10_000

        /** The reason a writing with more left after its portion plans the next. */
        private const val MORE = "sweep"

        /** The quiet after a change before the index is written: the changes of a moment written at once. */
        private const val QUIET_SECONDS = 1L
    }
}
