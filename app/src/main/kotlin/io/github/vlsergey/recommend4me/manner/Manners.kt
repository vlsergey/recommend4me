package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TaskCursor
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.NextWorks
import io.github.vlsergey.recommend4me.worklist.StageSweeps
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import io.github.vlsergey.recommend4me.worklist.WorkDocumentWriteEvent
import io.github.vlsergey.recommend4me.worklist.WorkStage
import io.github.vlsergey.recommend4me.worklist.markedAmong
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(Manners::class.java)

/**
 * The manners of this many items the models of the grades learn of were made again: the models may want to learn them.
 */
data class WorkMannerChangeEvent(val type: String, val items: Int)

/**
 * The tops of this many normalized authors of the content type [type] were made again or taken away: what is read of
 * them — what their texts are made of ([TextCounts]) — changed with them.
 */
data class AuthorMannerChangeEvent(val type: String, private val authors: Int)

/**
 * Every change of the manners of the works of the [scope] of the [type] made ([WorkStage.MANNERS]): the stages reading
 * them, or waiting for them, look again.
 */
data class WorkMannerFillEvent(val type: String, val scope: WorkScope)

/**
 * THE MANNERS OF THE TEXTS — THE STAGE [WorkStage.MANNERS] OF THE TASKS OVER THE WORKS ([StageSweeps]): of the works
 * whose chapters, data, items or language changed past its mark, the top of the words of every item's text made where
 * its text or language changed ([WorkManners]), the counts of its language with it, and the tops of their authors and
 * series made anew of their works' ([MannerGroups]) —; a task of the marked and rated works, and one of the others
 * after every other task, a [PORTION] of them a turn, the highest expected first; every work marked done, those whose
 * tops changed dated so, of every item of their works: the expectations read them. The tops of the languages made of
 * their counts by a task of their own after a quiet ([planLanguages]). No word fitted on every text of the type: every
 * work's top is its own (owner, 2026-12-01).
 */
@Component
class Manners(
    private val stores: Stores,
    private val tasks: Tasks,
    private val lists: ListIndexes,
    private val sweeps: StageSweeps,
    private val events: ApplicationEventPublisher,
) {
    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(MAKING) { left, reason ->
            val type = left.work.type ?: return@resumes
            val scopes = left.work.works?.let(::listOf) ?: WorkScope.entries
            scopes.forEach { plan(type, it, reason, left.cursor ?: TaskCursor.FIRST) }
        }
        tasks.resumption.resumes(LANGUAGES) { left, reason -> left.work.type?.let { planLanguages(it, reason) } }
    }

    /**
     * The start: of a type whose items' tops are not made as this version makes them — what the data say —, the stage
     * marked at nought, every item's top made again; of a language counted of no top made, its top.
     */
    @EventListener(ApplicationReadyEvent::class)
    fun started() =
        stores.types.forEach { type ->
            if (!type.mannerTops.made(MannerTops.ITEMS)) {
                sweeps.reset(STAGE, type.id, type.sources.map { it.id })
                type.mannerTops.markMade(MannerTops.ITEMS)
                WorkScope.entries.forEach { plan(type.id, it, "start", TaskCursor.FIRST) }
            }
            if (type.mannerTops.languages.unmade()) planLanguages(type.id, "start")
        }

    /** The documents of works written anew, of what their manners are made of changed: their manners made. */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        if (STAGE in event.stages) WorkScope.entries.forEach { plan(event.type, it, "items", TaskCursor.FIRST) }
    }

    /** The manners of the works of the [scope] of the [typeId] planned, for the [reason], from the [cursor]. */
    fun plan(typeId: String, scope: WorkScope, reason: String, cursor: TaskCursor) =
        tasks.plan(
            Task(MAKING, type = typeId, works = scope),
            null,
            reason,
            priority = NextWorks.priority(scope),
            cursor = cursor,
        ) {
            turn(typeId, scope, tasks.running?.cursor ?: TaskCursor.FIRST)?.let { tasks.again("sweep", cursor = it) }
        }

    /** The tops of the languages of the [typeId] made anew of their counts, after a quiet, for the [reason]. */
    fun planLanguages(typeId: String, reason: String) =
        tasks.plan(
            Task(LANGUAGES, type = typeId),
            Instant.now().plusSeconds(QUIET_SECONDS),
            reason,
            priority = TaskPriority.BACKGROUND,
        ) { reads ->
            stores.type(typeId)?.let { type ->
                val started = System.currentTimeMillis()
                val made = type.mannerTops.languages.make(reads, LanguageTops.WORDS)
                log.info(
                    "{}: the tops of the languages made: {}, in {} ms",
                    typeId,
                    made,
                    System.currentTimeMillis() - started,
                )
            }
        }

    /**
     * ONE TURN: the next [portion] works of the [scope] of the [typeId] whose manners are to be made, from the [cursor]
     * on, made; where the next turn goes on from — none when none is left.
     */
    internal fun turn(typeId: String, scope: WorkScope, cursor: TaskCursor, portion: Int = PORTION): TaskCursor? {
        val type = stores.type(typeId) ?: return null
        val taken = sweeps.next(STAGE, typeId, type.sources.map { it.id }, scope, cursor, portion)
        if (taken.isNotEmpty()) {
            val keys = taken.map { it.key }
            made(type, scope, keys)
            sweeps.done(STAGE, typeId, scope, keys)
            lists.of(typeId).commit()
        }
        if (taken.size < portion && sweeps.complete(STAGE, typeId, scope))
            events.publishEvent(WorkMannerFillEvent(typeId, scope))
        return taken.lastOrNull()?.cursor()?.takeIf { taken.size == portion }
    }

    /**
     * The tops of the works of the items [keys] made, and those changed dated with their authors' and series' works.
     */
    private fun made(type: TypeStore, scope: WorkScope, keys: List<ItemKey>) {
        val started = System.currentTimeMillis()
        val index = lists.of(type.id)
        val items = WorkManners.made(type, index, keys)
        sweeps.made(STAGE, type.id, scope, items)
        if (items.isEmpty()) return
        // The authors and the series of the works whose tops changed: theirs made anew, their works dated so
        val groups = MannerGroups.refresh(type, MannerGroups.ofItems(type, items))
        val dated = groups.dated - items
        if (dated.isNotEmpty()) type.works.changed(dated, WorkDatum.GROUPS, Instant.now())
        if (groups.authors > 0) events.publishEvent(AuthorMannerChangeEvent(type.id, groups.authors))
        // Of the works the models of the grades learn of alone: the manners of the others train them nothing
        val learnt = markedAmong(index, items + dated)
        if (learnt.isNotEmpty()) events.publishEvent(WorkMannerChangeEvent(type.id, learnt.size))
        planLanguages(type.id, "manner")
        log.info(
            "{}: of {} works the tops of {} items and of {} authors and series made or taken away, in {} ms",
            type.id,
            keys.size,
            items.size,
            groups.groups,
            System.currentTimeMillis() - started,
        )
    }

    companion object {
        private val MAKING = KeyedKind.MAKE_WORK_MANNERS

        private val LANGUAGES = WholeKind.MAKE_LANGUAGE_TOPS

        /** The stage of the tasks over the works it is. */
        private val STAGE = WorkStage.MANNERS

        /** The works a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        const val PORTION = 1000

        /** The quiet after the last top changed before the tops of the languages are made: the stage goes on. */
        private const val QUIET_SECONDS = 600L
    }
}
