package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.item.FacetValueWrites
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.item.SiteTagSynonymChangeEvent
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
 * THE VECTORS OF THE NAMES OF A SITE'S FANDOMS AND OF THEIR DESCRIPTIONS, MADE IN THE BACKGROUND: of the names and the
 * descriptions waiting since their change after they were last encoded (owner, 2026-12-15: "there must be no tasks of
 * several anchors; make it dates by the model of the data too"; [FacetValueWrites]), the one waiting longest first, a
 * [PORTION] a turn, each text not encoded yet by the text encoder in use encoded and kept by its source as any short
 * text ([PhraseVectors]) — what the universes alike one are told by ([UniverseViews.similar]), which reads only what is
 * kept — and every one dated encoded as it was when the portion was read. The encoder the site's were encoded by is
 * kept with the marks of the index of the list of the site's type: of another, every name and description waits again.
 * Planned as a site's pages are written, once they have paused, and as its file is opened when something waits.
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

    /**
     * A site's file opened: of one with names or descriptions of fandoms waiting — every one, of an encoder other than
     * the one they were encoded by —, their vectors planned.
     */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val site = site(event.source) ?: return
        val encoder = phrases.encoder()?.id ?: return
        encodedBy(site, encoder)
        val writes = site.store.valueWrites
        if (writes.namesWaiting(site.facet, 1).isNotEmpty() || writes.descriptionsWaiting(site.facet, 1).isNotEmpty())
            plan(event.source, START_DELAY_SECONDS, "start")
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
     * ONE TURN: the next [PORTION] names and descriptions of the site's fandoms waiting, those not encoded yet encoded
     * and kept, every one dated encoded; how many, and whether more are left.
     */
    private fun turn(site: Site): Turn {
        val encoder = phrases.encoder()?.id ?: return Turn(0, false)
        encodedBy(site, encoder)
        val started = System.currentTimeMillis()
        val at = Instant.now()
        val writes = site.store.valueWrites
        val names = writes.namesWaiting(site.facet, PORTION)
        val descriptions = writes.descriptionsWaiting(site.facet, PORTION)
        val texts = (names.values + descriptions.values).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val missing = phrases.missing(site.store, texts)
        if (missing.isNotEmpty()) phrases.of(site.store, missing)
        writes.namesEncoded(site.facet, names.keys, at)
        writes.descriptionsEncoded(site.facet, descriptions.keys, at)
        if (missing.isNotEmpty())
            log.info(
                "{}: of {} names and {} descriptions of fandoms waiting, {} texts encoded in {} ms",
                site.store.id,
                names.size,
                descriptions.size,
                missing.size,
                System.currentTimeMillis() - started,
            )
        return Turn(missing.size, names.size == PORTION || descriptions.size == PORTION)
    }

    /**
     * The site's names and descriptions of its fandoms of the [encoder] in use: of another than the one they were
     * encoded by, every one waiting again, and this one kept.
     */
    private fun encodedBy(site: Site, encoder: String) {
        val index = lists.of(stores.typeOf(site.store.id).id)
        val key = "fandomNames:${site.store.id}:encoder"
        if (index.stages.text(key) == encoder) return
        site.store.valueWrites.encodedAnew(site.facet)
        index.stages.changed(key, encoder)
        index.commit()
    }

    /** A site of fandoms: its store and the facet of its fandoms. */
    private class Site(val store: SourceStore, val facet: String)

    /** What a turn did: the texts encoded, and whether more are left. */
    private class Turn(val made: Int, val left: Boolean)

    private companion object {
        private val KIND = KeyedKind.ENCODE_FANDOM_NAMES

        /** The names and the descriptions a turn takes of each. */
        const val PORTION = 5000

        /** After the start: the sources read, the encoder loaded. */
        const val START_DELAY_SECONDS = 5 * 60L

        /** The quiet after a change: a page is sent several times as it grows. */
        const val QUIET_SECONDS = 10L
    }
}
