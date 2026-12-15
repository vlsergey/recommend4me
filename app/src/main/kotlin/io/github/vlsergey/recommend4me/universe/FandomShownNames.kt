package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(FandomShownNames::class.java)

/**
 * THE NAME EVERY UNIVERSE IS SHOWN BY, WORKED OUT AHEAD AND KEPT WITH IT (user, 2026-11-17): its own, else the name of
 * the first entry of the catalogue it is bound to in the user's languages, else the one worked out of its sites'
 * fandoms ([FandomNames.computed]) — a page of the list names its universes by their ids alone ([FandomNames.of]).
 * Worked out again in the queue of the computations after a quiet, of the universes of no name shown — chosen in the
 * database, a portion at a time —: on a change of the dictionary ([UniverseChangeEvent]), and as works come and bind
 * new fandoms.
 */
@Component
class FandomShownNames(private val stores: Stores, private val tasks: Tasks) {

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(WORK.kind) { _, reason -> plan(reason) }
    }

    /**
     * Works came with sites' fandoms not bound yet, bound now ([FandomNormalization]): new universes among them, or
     * universes whose names are worked out again. A work changed or removed otherwise binds no fandom (owner,
     * 2026-12-15).
     */
    @EventListener(SiteFandomBindingChangeEvent::class) fun fandomsBound() = plan("items")

    @EventListener(UniverseChangeEvent::class) fun universesChanged() = plan("universes")

    private fun plan(reason: String) {
        if (stores.types.none { it.type.universes }) return
        tasks.plan(WORK, Instant.now().plusSeconds(QUIET_SECONDS), reason) { keep() }
    }

    /**
     * The names of the universes of no name shown — every change of what names one forgets its name shown: its own
     * name, its sites' fandoms', its entries' — worked out now and kept: chosen in the database, never every universe.
     */
    fun keep() {
        val universes = stores.types.firstOrNull { it.type.universes }?.universes ?: return
        val started = System.currentTimeMillis()
        var after = 0L
        var named = 0
        do {
            // Read before what names them: a change after it leaves its universe to be named again
            val read = Instant.now()
            val unnamed = universes.fandoms.showing.unnamed(after, PORTION)
            val names =
                universes.shown
                    .of(unnamed.map(FandomRepository::value))
                    .mapNotNull { (value, name) -> FandomRepository.idOf(value)?.let { it to name } }
                    .toMap()
            universes.fandoms.showing.keep(names, read)
            named += names.size
            after = unnamed.lastOrNull() ?: after
        } while (unnamed.size == PORTION)
        log.info(
            "the names of {} universes of no name shown worked out in {} ms",
            named,
            System.currentTimeMillis() - started,
        )
    }

    private companion object {
        private val WORK = Task(KeyedKind.NAME_FANDOMS)

        /** The universes named a reading at most. */
        const val PORTION = 1000

        /**
         * The quiet after a change before the names are worked out again: the changes of an import's batches at once.
         */
        const val QUIET_SECONDS = 30L
    }
}
