package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.author.AuthorWorksChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.series.SeriesWorksChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import io.github.vlsergey.recommend4me.worklist.trainingAmong
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(GroupMannerChanges::class.java)

/**
 * Authors and series have separate inputs and separate queue entries. A changed work dates the groups that contain it.
 * A change in membership dates the group even if none of its works changed their text. The tasks take pending groups by
 * date alone, including after a restart.
 */
@Component
class GroupMannerChanges(
    private val stores: Stores,
    private val tasks: Tasks,
    private val lists: ListIndexes,
    private val events: ApplicationEventPublisher,
) {
    // What the last run of the application left undone of them: planned again by the queue at its start
    init {
        tasks.resumption.resumes(AUTHORS) { _, reason -> planAuthors(reason) }
        tasks.resumption.resumes(SERIES) { left, reason -> left.work.type?.let { planSeries(it, reason) } }
    }

    /**
     * A type opened: of authors or series of it whose lists of works changed after their manners were made — what the
     * data say, a series made anew by a migration among them —, their manners planned.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        if (stores.authorWorks.mannerWaiting(1).isNotEmpty()) planAuthors("start")
        if (type.series.mannerWaiting(1).isNotEmpty()) planSeries(type.id, "start")
    }

    /** Record all affected authors before scheduling one task, even when a work has multiple editions. */
    @EventListener
    fun authorWords(event: WorkWordStatisticsChangeEvent) {
        val type = stores.type(event.type) ?: return
        val authors = MannerGroups.authorsOfWorks(type, event.works)
        if (authors.isEmpty()) return
        type.groupTops.wordsChanged(MannerGroup.AUTHOR, authors, event.at)
        planAuthors("manner")
    }

    /** Series membership belongs to the normalized work. */
    @EventListener
    fun seriesWords(event: WorkWordStatisticsChangeEvent) {
        val type = stores.type(event.type) ?: return
        val series = type.series.ofWorks(event.works).values
        if (series.isEmpty()) return
        type.groupTops.wordsChanged(MannerGroup.SERIES, series, event.at)
        planSeries(type.id, "manner")
    }

    @EventListener(AuthorWorksChangeEvent::class) fun authorsChanged() = planAuthors("authorWorks")

    @EventListener fun seriesChanged(event: SeriesWorksChangeEvent) = planSeries(event.type, "seriesWorks")

    /** Further events join the same queue entry without postponing it. */
    private fun planAuthors(reason: String) =
        tasks.plan(Task(AUTHORS), null, reason, priority = TaskPriority.BACKGROUND) {
            if (authorsTurn()) tasks.again("portion")
        }

    private fun planSeries(typeId: String, reason: String) =
        tasks.plan(Task(SERIES, type = typeId), null, reason, priority = TaskPriority.BACKGROUND) {
            if (seriesTurn(typeId)) tasks.again("portion")
        }

    /**
     * ONE TURN OF THE AUTHORS: the next [PORTION] authors waiting, their manners made anew of the works of every type;
     * whether more are left.
     */
    private fun authorsTurn(): Boolean {
        val at = Instant.now()
        val authors = stores.authorWorks.mannerWaiting(PORTION)
        val changed = MannerGroups.refresh(stores.types, MannerGroup.AUTHOR, authors)
        changed.forEach { (type, items) ->
            made(type, items, "authors")
            events.publishEvent(AuthorMannerChangeEvent(type.id))
        }
        stores.authorWorks.mannerMade(authors, at)
        return authors.size == PORTION
    }

    /** ONE TURN OF THE SERIES of the [typeId]: the next [PORTION] series waiting, made anew; whether more are left. */
    private fun seriesTurn(typeId: String): Boolean {
        val type = stores.type(typeId) ?: return false
        val at = Instant.now()
        val series = type.series.mannerWaiting(PORTION)
        MannerGroups.refresh(listOf(type), MannerGroup.SERIES, series).forEach { (store, items) ->
            made(store, items, "series")
        }
        type.series.mannerMade(series, at)
        return series.size == PORTION
    }

    /** The new aggregate is a feature of its members. Only predictions use this date. */
    private fun made(type: TypeStore, items: Set<ItemKey>, what: String) {
        val at = Instant.now()
        val index = lists.of(type.id)
        index.set(WorkDatum.TEXT_MANNERS.column, items.associateWith { at })
        index.commit()
        events.publishEvent(WorkMannerFillEvent(type.id))
        val learnt = trainingAmong(type, items)
        if (learnt.isNotEmpty()) events.publishEvent(WorkMannerChangeEvent(type.id, learnt.size))
        log.info("{}: word statistics of {} changed for {} items", type.id, what, items.size)
    }

    companion object {
        private val AUTHORS = KeyedKind.MAKE_AUTHOR_MANNERS
        private val SERIES = KeyedKind.MAKE_SERIES_MANNERS

        /** The authors or the series a turn takes. */
        const val PORTION = 1000
    }
}
