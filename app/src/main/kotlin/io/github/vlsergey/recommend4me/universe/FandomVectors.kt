package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.item.SiteTagSynonymChangeEvent
import io.github.vlsergey.recommend4me.item.ValueChange
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.textvector.PhraseVectors
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(FandomVectors::class.java)

/**
 * THE VECTORS OF THE NAMES OF A SITE'S FANDOMS AND OF THEIR DESCRIPTIONS, MADE IN THE BACKGROUND: a consumer of the
 * dates the site's names and descriptions of its fandoms were written ([ValueChange]; owner, 2026-12-14: no hash, the
 * dates), taking them in their order from where it stands, a [PORTION] a turn, each text not encoded yet by the text
 * encoder in use encoded and kept by its source as any short text ([PhraseVectors]) — what the universes alike one are
 * told by ([UniverseViews.similar]), which reads only what is kept. Where it stands is kept with the marks of the index
 * of the list of the site's type, with the encoder it read for: of another encoder, the reading begins again from the
 * first. Planned as a site's pages are written, once they have paused, and as its file is opened when something is
 * left.
 */
@Component
class FandomVectors(
    private val stores: Stores,
    private val phrases: PhraseVectors,
    private val tasks: Tasks,
    private val lists: ListIndexes,
    private val events: ApplicationEventPublisher,
) {
    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(KIND) { left, reason ->
            left.work.source?.let { plan(it, START_DELAY_SECONDS, reason) }
        }
    }

    /** A site's file opened: of one with names or descriptions of fandoms written after where the reading stands. */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val site = site(event.source) ?: return
        val (names, descriptions) = changed(site, 1)
        if (names.isNotEmpty() || descriptions.isNotEmpty()) plan(event.source, START_DELAY_SECONDS, "start")
    }

    /** A site's pages written: its fandoms named, maybe new ones, or said anew. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = plan(event.source, QUIET_SECONDS, "items")

    /** A site told the other names of its values: each a name written, of its fandoms maybe. */
    @EventListener fun synonymsTold(event: SiteTagSynonymChangeEvent) = plan(event.source, QUIET_SECONDS, "synonyms")

    /**
     * The vectors of the [source] made after the quiet, in the queue of the works; the [reason], a key the interface
     * words, told there. Those made told out of the queue; a failure told in the log, and the next change plans it
     * again.
     */
    private fun plan(source: String, delaySeconds: Long, reason: String) {
        if (site(source) == null) return
        tasks.plan(
            Task(KIND, source = source),
            Instant.now().plusSeconds(delaySeconds),
            reason,
            after = { made: Int -> if (made > 0) events.publishEvent(FandomVectorChangeEvent(made)) },
        ) {
            val turn = site(source)?.let(::turn)
            if (turn?.left == true) tasks.again("portion")
            turn?.made ?: 0
        }
    }

    /** The [source]'s store and the facet of its fandoms, of a site of a type of universes that has one. */
    private fun site(source: String): Site? {
        val store = stores.source(source)?.takeIf { stores.typeOf(source).type.universes }
        return store?.let { UniverseFacet.fandomFacet(it.schema) }?.let { Site(store, it) }
    }

    /**
     * ONE TURN: the next [PORTION] names and descriptions of the site's fandoms written after where the reading stands,
     * those not encoded yet encoded and kept; how many, and whether more are left.
     */
    private fun turn(site: Site): Turn {
        val started = System.currentTimeMillis()
        val (names, descriptions) = changed(site, PORTION)
        val texts = (names + descriptions).map { it.second.trim() }.filter { it.isNotEmpty() }.distinct()
        val missing = phrases.missing(site.store, texts)
        if (missing.isNotEmpty()) phrases.of(site.store, missing)
        val index = lists.of(stores.typeOf(site.store.id).id)
        val encoder = phrases.encoder()?.id ?: return Turn(0, false)
        names.lastOrNull()?.let { index.stages.changed(site.key(NAMES), Cursor(encoder, it.first).toString()) }
        descriptions.lastOrNull()?.let { index.stages.changed(site.key(SAID), Cursor(encoder, it.first).toString()) }
        if (names.isNotEmpty() || descriptions.isNotEmpty()) index.commit()
        if (missing.isNotEmpty())
            log.info(
                "{}: of {} names and {} descriptions of fandoms written, {} texts encoded in {} ms",
                site.store.id,
                names.size,
                descriptions.size,
                missing.size,
                System.currentTimeMillis() - started,
            )
        return Turn(missing.size, names.size == PORTION || descriptions.size == PORTION)
    }

    /**
     * The site's names and descriptions of its fandoms written after where the reading of each stands, [limit] of each:
     * of where it stands for another encoder than the one in use, from the first.
     */
    private fun changed(
        site: Site,
        limit: Int,
    ): Pair<List<Pair<ValueChange, String>>, List<Pair<ValueChange, String>>> {
        val encoder = phrases.encoder()?.id ?: return emptyList<Pair<ValueChange, String>>() to emptyList()
        val index = lists.of(stores.typeOf(site.store.id).id)
        fun from(what: String) = Cursor.parse(index.stages.text(site.key(what)))?.takeIf { it.encoder == encoder }?.at
        return site.store.valueWrites.namesChangedAfter(site.facet, from(NAMES), limit) to
            site.store.valueWrites.descriptionsChangedAfter(site.facet, from(SAID), limit)
    }

    /** A site of fandoms: its store and the facet of its fandoms. */
    private class Site(val store: SourceStore, val facet: String) {
        /** The key of where the reading of [what] of the site stands, among the marks of the index of the list. */
        fun key(what: String) = "fandomVectors:${store.id}:$what"
    }

    /** What a turn did: the texts encoded, and whether more are left. */
    private class Turn(val made: Int, val left: Boolean)

    /** Where a reading stands, for the [encoder] it read for. */
    private data class Cursor(val encoder: String, val at: ValueChange) {
        /**
         * As kept among the marks of the index of the list: the date whole, as the database keeps it, or "-" of none.
         */
        override fun toString() = "$encoder|${at.at ?: "-"}|${at.key}"

        companion object {
            /** The encoder, the date and the key. */
            private const val PARTS = 3

            fun parse(text: String?): Cursor? =
                text
                    ?.split('|', limit = PARTS)
                    ?.takeIf { it.size == PARTS }
                    ?.let { (encoder, at, key) ->
                        Cursor(encoder, ValueChange(if (at == "-") null else Instant.parse(at), key))
                    }
        }
    }

    private companion object {
        private val KIND = KeyedKind.ENCODE_FANDOM_NAMES

        /** The names and the descriptions a turn takes of each. */
        const val PORTION = 5000

        /** After the start: the sources read, the encoder loaded. */
        const val START_DELAY_SECONDS = 5 * 60L

        /** The quiet after a change: a page is sent several times as it grows. */
        const val QUIET_SECONDS = 10L

        /** What of a site's fandoms a reading is of: their names, what the site says of them. */
        const val NAMES = "names"
        const val SAID = "descriptions"
    }
}
