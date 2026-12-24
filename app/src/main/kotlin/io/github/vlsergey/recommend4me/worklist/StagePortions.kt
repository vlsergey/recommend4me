package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(StagePortions::class.java)

/**
 * A portion of works a stage took ([StagePortions.next]): the [works], when they were taken ([at] — before the stage
 * read anything of them, its models or the sites' data: what every work it did is marked done by and what it made is
 * dated by), and whether more works were due beyond them ([more]: the task plans itself again).
 */
class TakenPortion(val works: List<TakenWork>, val at: Instant, val more: Boolean) {
    /** The keys of the works. */
    val keys: List<ItemKey>
        get() = works.map { it.key }

    /**
     * Once the portion is done, the date the stage's values of every work are current as of (owner, 2026-12-14: "after
     * a portion is processed we can write that the values are current as of the latest old date of computing among the
     * portion; so with every portion this time comes nearer and nearer to the present"): the works due are taken the
     * one done longest ago first, so those left were done no earlier than the latest of the portion — of none left, as
     * of when it was taken. A work skipped within the portion still bounds the date, even in the last portion.
     */
    fun current(completed: Set<ItemKey>): Instant {
        val waiting = works.firstOrNull { it.key !in completed }
        if (waiting != null) return waiting.done ?: Instant.EPOCH
        return if (more) works.last().done ?: Instant.EPOCH else at
    }
}

/**
 * THE PORTIONS OF THE STAGES OF THE TASKS OVER THE WORKS (owner, 2026-12-14: "there must be no notion of a pass, of its
 * horizon and the rest"): of every item the date the stage last did it ([WorkStage.column]) — the moment the portion
 * was taken, before the stage read its models and the sites' data —, and of every stage and source the date of the last
 * change that asks every work of it done anew ([require]: its models fitted anew, an encoder of another, a dictionary
 * changed), kept with the commits of the index of the list. A work is due ([StageDue]) when the stage did it before
 * that date, or before a kind of its own data the stage reads last changed ([WorkStage.reads]); a task takes one
 * portion of them, the one done longest ago first ([NextWorks]), marks them done ([done]), dates what came out other
 * than it was ([made]), and plans itself again while more are due — no other parameter: those done no longer pass.
 */
@Component
class StagePortions(private val lists: ListIndexes, private val tasks: Tasks) {
    /**
     * The progress of every stage's works told in the log (owner, 2026-12-01), by its type and stage, from its first
     * portion to the one after which none is due: what the stage itself tells as it goes, never read to answer a
     * request.
     */
    private val progresses = ConcurrentHashMap<String, LoggedProgress>()

    /**
     * The next [portion] works of the [typeId] the [stage] is to do, of the [sources], the one it did longest ago
     * first; taken now.
     */
    fun next(stage: WorkStage, typeId: String, sources: Collection<String>, portion: Int): TakenPortion {
        val at = Instant.now()
        val index = lists.of(typeId)
        val due = StageDue.of(index, stage, sources)
        val key = "$typeId/$stage"
        // One more than the portion: whether any is left beyond it
        val taken = NextWorks.next(index, due, portion + 1)
        val works = taken.take(portion)
        if (works.isEmpty()) {
            progresses.remove(key)?.endedIfLong()
            // Nothing due: every work current as of now, kept with the index's next commit
            index.stages.changed(currentKey(stage), at)
        } else {
            // What is left counted only as the stage goes past its first portion: most are done in one
            progresses.computeIfAbsent(key) {
                LoggedProgress(log, "$typeId: the stage $stage of the works") { NextWorks.left(index, due) }
            }
        }
        return TakenPortion(works, at, taken.size > portion)
    }

    /**
     * Whether the [stage] is still to do a work of the [sources] of the [typeId] the user marked or rated: what the
     * models of the grades, made of those works' values, wait for.
     */
    fun anyMarkedDue(stage: WorkStage, typeId: String, sources: Collection<String>): Boolean {
        val index = lists.of(typeId)
        return NextWorks.anyMarked(index, StageDue.of(index, stage, sources))
    }

    /**
     * The [keys] done of the [stage] by the portion [taken], in place, and the date its values are current as of
     * ([TakenPortion.current]) kept beside, to be committed with them; how many told the run of its task.
     */
    fun done(stage: WorkStage, typeId: String, taken: TakenPortion, keys: Collection<ItemKey>) {
        val index = lists.of(typeId)
        val completed = keys.toSet()
        // Count only completed members of this portion. The lazy count of what remains still includes this batch.
        val key = "$typeId/$stage"
        val count = taken.works.count { it.key in completed }
        progresses[key]?.advance(count.toLong())
        stage.done(index, keys, taken.at)
        index.stages.changed(currentKey(stage), taken.current(completed))
        if (!taken.more && count == taken.works.size) progresses.remove(key)?.endedIfLong()
        tasks.running?.result(TaskResultKey.WORKS, keys.size.toLong())
    }

    /**
     * The date the values of the [stage] of every work of the [typeId] are current as of ([TakenPortion.current]): what
     * the page of the background works shows of its task; none before any portion was done, and the beginning of the
     * epoch while a work of it was never done.
     */
    fun currentAsOf(stage: WorkStage, typeId: String): Instant? = lists.of(typeId).stages.since(currentKey(stage))

    /**
     * What the [stage] made of the [keys] came out other than it was: dated, in place, by when its portion was taken
     * [at] — the stages reading it find it newer than they did it.
     */
    fun made(stage: WorkStage, typeId: String, keys: Collection<ItemKey>, at: Instant) {
        val output = stage.output ?: return
        lists.of(typeId).set(output.column, keys.associateWith { at })
    }

    /**
     * Every work of the [sources] of the [typeId] to be done of the [stage] again — its models fitted anew, an encoder
     * of another, what it reads of a dictionary changed —: done before now; committed.
     */
    fun require(stage: WorkStage, typeId: String, sources: Collection<String>) {
        val index = lists.of(typeId)
        val now = Instant.now()
        sources.forEach { source ->
            val key = StageDue.requiredKey(stage, source)
            if ((index.stages.since(key) ?: Instant.EPOCH) < now) index.stages.changed(key, now)
        }
        index.commit()
    }

    /**
     * The documents of an index written, of the kinds of data [changed] — every kind a new document is dated of —: the
     * stages to look again, those reading what changed and those reading what those make.
     */
    fun written(changed: Collection<WorkDatum>): Set<WorkStage> = WorkStage.reached(changed)

    /** The key the date the values of the [stage] are current as of is kept by. */
    private fun currentKey(stage: WorkStage) = "current:${stage.name}"
}
