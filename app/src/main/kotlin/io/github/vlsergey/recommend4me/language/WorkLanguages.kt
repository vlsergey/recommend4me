package io.github.vlsergey.recommend4me.language

import io.github.vlsergey.recommend4me.correction.AgentAnswers
import io.github.vlsergey.recommend4me.correction.Answering
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.item.filterId
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.search.SearchDocuments
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TextDef
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * THE LANGUAGE A WORK'S TEXTS TELL, WRITTEN INTO ITS FIELD AS THEY ARE WRITTEN (owner, 2026-12-11: "the language of a
 * work is told automatically at once of the whole work… written, if it differs, into the work's language, and indexed
 * so"; "telling the language as a new chapter is written should be no hard operation"): a site's item written, or its
 * chapters, its texts — its own and its chapters, in their order — read till their language is sure ([TextLanguage])
 * and answered on in the field of the language its texts are in ([SearchDocuments.languageField]: the work's of a book,
 * the description's of a game) as an agent answers — "AI" by it, the owner's ✓ or ✕ making it the owner's
 * (docs/tagging.md, section 2a) —, where what the work has there says another; the owner's word left as it is. Done as
 * the item is written, a request's own work: a few pieces of text through the detector, no queue.
 */
@Component
class WorkLanguages(
    private val stores: Stores,
    private val lists: ListIndexes,
    private val agents: AgentAnswers,
    private val answering: Answering,
) {
    /** Items of a site written: their texts may say another language now. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = told(event.source, event.ids)

    /** The chapters of an item written. */
    @EventListener fun chaptersWritten(event: SiteItemChapterChangeEvent) = told(event.source, event.ids)

    /**
     * The languages of the texts of the items [ids] of the [source] told and answered on where the work says another.
     */
    private fun told(source: String, ids: List<Long>) {
        val s = stores.source(source)
        val field = s?.let { SearchDocuments.languageField(it.schema) }?.let { s.schema.facet(it) }
        if (s == null || field == null) return
        val told = toldOf(s, field, ids)
        if (told.isNotEmpty())
            agents.answerEach(s, field.key, told, TextLanguage.TELLER) { id, value ->
                answering.write(s, id, field.key, value.text, true, saidBy = TextLanguage.TELLER)
            }
    }

    /** Of the items [ids] of [s], the language their texts tell where the work has another in the [field]. */
    private fun toldOf(s: SourceStore, field: FacetDef, ids: List<Long>): Map<Long, ValueKey> {
        val texts = s.items.textsOf(ids, prose(s.schema), TextForm.NORMALIZED)
        val chapters = s.parts.titlesOf(ids)
        val answered = s.corrections.facetsOf(ids)
        // What the work has there as its list shows it: the site's, the model's kept, the user's word on top
        val shown = ListFacetValues.of(lists.of(s.type), ids.map { ItemKey(s.id, it) })
        val filter = filterId(s, field)
        return ids.mapNotNull { id ->
                val read =
                    texts[id].orEmpty().values.asSequence() +
                        chapters[id].orEmpty().asSequence().mapNotNull { (part, _) -> chapter(s, id, part) }
                val has =
                    answered[id].orEmpty().firstOrNull { it.facet == field.key && it.added }?.key?.text
                        ?: shown[ItemKey(s.id, id)]?.get(filter)?.firstOrNull()
                TextLanguage.of(read)?.takeIf { it != has }?.let { id to ValueKey.Word(it) }
            }
            .toMap()
    }

    /**
     * The keys of the texts of a site's item that are prose — what the work is about, what its author adds
     * ([TextDef.role]) —: a line of the names of its pairings, a link, a title of the original tell no language, and a
     * line of a hundred names was told Chechen (2026-12-11).
     */
    private fun prose(schema: SourceSchema): List<String> = schema.texts.filter { it.role != null }.map { it.key }

    /** The text of the chapter [part] of the item [id], read when the ones before it did not tell enough. */
    private fun chapter(s: SourceStore, id: Long, part: String): String? =
        s.parts.textsOf(id, listOf(part), TextForm.NORMALIZED)[part]
}
