package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.item.SiteItemRemoveEvent
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.work.WorkGroupChangeEvent
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import io.github.vlsergey.recommend4me.worklist.markedAmong
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(GroupMannerChanges::class.java)

/**
 * THE MANNERS OF THE AUTHORS AND OF THE SERIES WHOSE LISTS OF WORKS CHANGED (owner, 2026-11-27: "the timestamp of the
 * update of the list of works"), each by the dates of its own rows (owner, 2026-12-15: "there must be no tasks of
 * several anchors; make it dates by the model of the data too"): two works of the queue, the normalized authors of
 * every type (`normalized_author.works_at`: a work naming them or not any more, an author bound, merged or taken apart,
 * a work of theirs removed) and the normalized series of a type (`normalized_series.works_at`), each taking those whose
 * list changed after their manner was last made (`manner_at`), the one waiting longest first, a [PORTION] a turn, their
 * tops made anew of what they hold now ([MannerGroups]) and the works of those that changed dated so
 * ([WorkDatum.WORK_AUTHORS_AND_SERIES]): the expectations read them. A group is dated made of what it was as the
 * portion was read: a change of it meanwhile makes it wait again.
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

    /** Works merged, taken apart, put in a series or out of one, authors merged or taken apart. */
    @EventListener fun regrouped(event: WorkGroupChangeEvent) = plan(event.type, "regrouped")

    /** Items written: an author named or not any more, a work moved to another series. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = plan(stores.typeOf(event.source).id, "items")

    /** An item removed: its authors and its series hold one work fewer. */
    @EventListener fun removed(event: SiteItemRemoveEvent) = plan(event.type, "removal")

    /** The manners of the authors and of the series of the [typeId] whose lists of works changed planned. */
    private fun plan(typeId: String, reason: String) {
        planAuthors(reason)
        planSeries(typeId, reason)
    }

    /** The manners of the authors whose lists of works changed planned, after a quiet, for the [reason]. */
    private fun planAuthors(reason: String) =
        tasks.plan(Task(AUTHORS), Instant.now().plusSeconds(QUIET_SECONDS), reason) {
            if (authorsTurn()) tasks.again("portion")
        }

    /** The manners of the series of the [typeId] whose lists of works changed planned, after a quiet. */
    private fun planSeries(typeId: String, reason: String) =
        tasks.plan(Task(SERIES, type = typeId), Instant.now().plusSeconds(QUIET_SECONDS), reason) {
            if (seriesTurn(typeId)) tasks.again("portion")
        }

    /**
     * ONE TURN OF THE AUTHORS: the next [PORTION] authors waiting, their manners made anew of the works of every type;
     * whether more are left.
     */
    private fun authorsTurn(): Boolean {
        val at = Instant.now()
        val authors = stores.authorWorks.mannerWaiting(PORTION)
        stores.types.forEach { type -> made(type, authors.map { GroupRef(MannerGroup.AUTHOR, it) }, "authors") }
        stores.authorWorks.mannerMade(authors, at)
        return authors.size == PORTION
    }

    /** ONE TURN OF THE SERIES of the [typeId]: the next [PORTION] series waiting, made anew; whether more are left. */
    private fun seriesTurn(typeId: String): Boolean {
        val type = stores.type(typeId) ?: return false
        val at = Instant.now()
        val series = type.series.mannerWaiting(PORTION)
        made(type, series.map { GroupRef(MannerGroup.SERIES, it) }, "series")
        type.series.mannerMade(series, at)
        return series.size == PORTION
    }

    /**
     * The manners of the [groups] made anew of the works of the [type], the works of those that changed dated so, told;
     * [what] they are named in the log.
     */
    private fun made(type: TypeStore, groups: List<GroupRef>, what: String) {
        if (groups.isEmpty()) return
        val started = System.currentTimeMillis()
        val made = MannerGroups.refresh(type, groups.toSet())
        val dated = made.dated
        if (dated.isNotEmpty()) type.works.changed(dated, WorkDatum.WORK_AUTHORS_AND_SERIES, Instant.now())
        if (made.authors > 0) events.publishEvent(AuthorMannerChangeEvent(type.id, made.authors))
        // Of the works the models of the grades learn of alone: the manners of the others train them nothing
        val learnt = markedAmong(lists.of(type.id), dated)
        if (learnt.isNotEmpty()) events.publishEvent(WorkMannerChangeEvent(type.id, learnt.size))
        log.info(
            "{}: of {} {} of lists of works changed, {} works of tops changed dated, in {} ms",
            type.id,
            groups.size,
            what,
            dated.size,
            System.currentTimeMillis() - started,
        )
    }

    companion object {
        private val AUTHORS = KeyedKind.MAKE_AUTHOR_MANNERS
        private val SERIES = KeyedKind.MAKE_SERIES_MANNERS

        /** The authors or the series a turn takes. */
        const val PORTION = 1000

        /** The quiet after the last change before the manners are made: a reader reads on. */
        private const val QUIET_SECONDS = 60L
    }
}
