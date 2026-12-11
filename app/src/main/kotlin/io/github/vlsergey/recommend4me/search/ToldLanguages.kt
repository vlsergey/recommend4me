package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.correction.AgentAnswers
import io.github.vlsergey.recommend4me.correction.Answering
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.value.ValueKey
import org.springframework.stereotype.Component

/**
 * THE LANGUAGE A WORK'S TEXTS TELL, WRITTEN INTO ITS FIELD (owner, 2026-12-11: "the language of a work is told
 * automatically at once of the whole work… written, if it differs, into the work's language, and indexed so"): what the
 * search plugin told of the whole of a work's text as it wrote its document ([IndexWriting.told]) answered on the field
 * the document's language is of ([SearchDocuments.languageField]) as an agent answers — "AI" by it, the owner's ✓ or ✕
 * making it the owner's (docs/tagging.md, section 2a) —, where the document says another; the owner's word left as it
 * is. The works of a source answered on at once, their models told once.
 */
@Component
class ToldLanguages(private val agents: AgentAnswers, private val answering: Answering) {

    /**
     * The [languages] [saidBy] told of the texts of the works of the [documents] of the [type] answered on, each where
     * its document says another.
     */
    fun answered(
        type: TypeStore,
        documents: Map<ItemKey, SearchDocument>,
        languages: Map<ItemKey, String>,
        saidBy: String,
    ) {
        languages
            .filter { (key, language) -> key in documents && documents.getValue(key).language != language }
            .entries
            .groupBy({ it.key.source }, { it.key.id to ValueKey.Word(it.value) })
            .forEach { (source, told) ->
                val s = type.source(source) ?: return@forEach
                val field = SearchDocuments.languageField(s.schema) ?: return@forEach
                agents.answerEach(s, field, told.toMap(), saidBy) { id, value ->
                    answering.write(s, id, field, value.text, true, saidBy = saidBy)
                }
            }
    }
}
