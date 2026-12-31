package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.api.TagCataloguesApi
import io.github.vlsergey.recommend4me.api.model.FoundTagEntry
import io.github.vlsergey.recommend4me.api.model.HierarchyOffer as ApiHierarchyOffer
import io.github.vlsergey.recommend4me.api.model.HierarchyOfferKind
import io.github.vlsergey.recommend4me.api.model.HierarchyOffers as ApiHierarchyOffers
import io.github.vlsergey.recommend4me.api.model.TagAboveRequest
import io.github.vlsergey.recommend4me.api.model.TagEntryRequest
import io.github.vlsergey.recommend4me.api.model.TagInfo
import io.github.vlsergey.recommend4me.api.model.TagRef
import io.github.vlsergey.recommend4me.api.model.TooGeneralRequest
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.universe.catalogueSilent
import java.time.Instant
import org.jooq.exception.IntegrityConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

private val log = LoggerFactory.getLogger(TagCataloguesController::class.java)

/** The entries of the catalogues the tags are bound to, and the offers of the tags' graph by them. */
@RestController
class TagCataloguesController(
    private val tags: Tags,
    private val entries: TagEntries,
    private val offers: HierarchyOffers,
    private val renaming: TagRenaming,
    private val showing: TagShowing,
    /** The user's languages: of an entry's texts, those of the first that has them are shown. */
    @Value("\${recommend4me.languages:ru,en}") private val languages: List<String>,
) : TagCataloguesApi {

    override fun findTagEntries(query: String): ResponseEntity<List<FoundTagEntry>> {
        val t = tags.requiredScope()
        return ResponseEntity.ok(
            asking { entries.findEntries(t, query) }
                .map { f ->
                    FoundTagEntry(
                        f.catalogue,
                        f.entry.id,
                        f.entry.url,
                        f.tags.map { (key, name) -> TagRef(key, name) },
                        f.entry.labels.inFirstOf(languages),
                        f.entry.descriptions.inFirstOf(languages),
                    )
                }
        )
    }

    override fun bindTagEntry(tagEntryRequest: TagEntryRequest): ResponseEntity<TagInfo> {
        val t = tags.requiredScope()
        val r = tagEntryRequest
        return orNotFound { entries.bindEntry(t, r.tag, r.catalogue, r.entry, r.bound, r.saidBy) }
    }

    override fun listHierarchyOffers(): ResponseEntity<ApiHierarchyOffers> {
        val t = tags.requiredScope()
        val read = offers.kept(t)
        val (names, kept) = offers.namesOf(t, read.offers)
        fun label(ref: TagEntryRef) = kept[ref]?.labels?.inFirstOf(languages) ?: ref.entry
        return ResponseEntity.ok(
            ApiHierarchyOffers(
                pending = read.pending,
                offers =
                    read.offers.map { o ->
                        ApiHierarchyOffer(
                            kind = HierarchyOfferKind.valueOf(o.kind.name),
                            catalogue = o.catalogue,
                            tags = o.tags.map { TagRef(it, names[it] ?: it) },
                            path = o.way.map(::label),
                            graded = o.graded,
                            levels = o.levels,
                            existing = o.existing?.let { TagRef(it, names[it] ?: it) },
                            rejected = o.rejected,
                            entry = o.entry?.entry,
                            url = o.entry?.let { kept[it]?.url },
                        )
                    },
            )
        )
    }

    override fun judgeTagEntryTooGeneral(tooGeneralRequest: TooGeneralRequest): ResponseEntity<Unit> {
        val t = tags.requiredScope()
        val r = tooGeneralRequest
        return try {
            t.tags.entries.kinds.setTooGeneral(TagEntryRef(r.catalogue, r.entry), r.tooGeneral, Instant.now())
            // Shown on the offers kept at once; the offers above it worked out anew after the quiet
            renaming.schedule("tags")
            ResponseEntity.noContent().build()
        } catch (e: IntegrityConstraintViolationException) {
            // An entry never read is none the offers are of
            throw Refusal.NO_SUCH_ENTRY.refuse(HttpStatus.NOT_FOUND, "${r.catalogue}:${r.entry} is no entry read")
                .apply { initCause(e) }
        }
    }

    override fun createTagAbove(tagAboveRequest: TagAboveRequest): ResponseEntity<TagInfo> {
        val t = tags.requiredScope()
        val r = tagAboveRequest
        return orNotFound { entries.createAbove(t, t.facet, r.catalogue, r.entry, r.children, r.tag) }
    }

    override fun refreshTagEntries(tag: String): ResponseEntity<TagInfo> {
        val t = tags.requiredScope()
        return orNotFound { entries.refreshEntries(t, t.facet, tag) }
    }

    /** The tag [act] gives back; refused when it gives none — no such tag —, or as [asking] refuses. */
    private fun orNotFound(act: () -> NamedTag?): ResponseEntity<TagInfo> =
        asking(act)?.let { ResponseEntity.ok(showing.of(it)) } ?: Refusal.NO_SUCH_TAG.notFound("No such tag")

    /**
     * What [act] gives, asking the catalogues of tags: refused as it refuses — no such catalogue or entry —, and as the
     * catalogue silent of whatever else fails there.
     */
    // A boundary: a catalogue is a plugin asking a site, and whatever breaks there — the network, the site's answer,
    // the plugin — is the catalogue's silence to the user (502), as the universes' (#65)
    @Suppress("TooGenericExceptionCaught")
    private fun <T> asking(act: () -> T): T =
        try {
            act()
        } catch (e: Refused) {
            throw e
        } catch (e: Exception) {
            log.warn("A catalogue of tags did not answer: {}", e.message)
            throw catalogueSilent(e)
        }
}
