package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.DictionaryNotesApi
import io.github.vlsergey.recommend4me.api.ainotes.model.DictionaryNote
import io.github.vlsergey.recommend4me.api.ainotes.model.NewDictionaryNote
import io.github.vlsergey.recommend4me.api.ainotes.model.NotedTag
import io.github.vlsergey.recommend4me.tag.PluginTags
import io.github.vlsergey.recommend4me.universe.PluginUniverses
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity

/**
 * WHAT THE AI AGENTS KEEP IN MIND OF THE TAGS AND THE UNIVERSES (docs/tagging.md, section 6): an agent not sure what a
 * tag or a universe is about reads its notes, and writes what it learnt; a note found wrong goes.
 */
class DictionaryNotesController(
    private val notes: AgentNotes,
    private val tags: PluginTags,
    private val universes: PluginUniverses,
) : DictionaryNotesApi {
    private val kept
        get() = notes.dictionary

    override fun listDictionaryNotes(
        tag: List<String>?,
        universe: List<String>?,
    ): ResponseEntity<List<DictionaryNote>> {
        val tagIds = tag.orEmpty().map(tags::idOf)
        val universeIds = universe.orEmpty().map(universes::idOf)
        require(tagIds.isNotEmpty() || universeIds.isNotEmpty()) { "No tag and no universe asked" }
        return ResponseEntity.ok(shown(kept.of(tagIds, universeIds)))
    }

    override fun addDictionaryNotes(newDictionaryNote: List<NewDictionaryNote>): ResponseEntity<List<DictionaryNote>> {
        val written = newDictionaryNote.map {
            require((it.tag == null) != (it.universe == null)) { "A note is of one tag or of one universe" }
            require(it.text.isNotBlank()) { "A note of no text" }
            NewNote(it.tag?.let(tags::idOf), it.universe?.let(universes::idOf), it.text, it.source, it.agent)
        }
        val ids = kept.add(written, Instant.now())
        val byId =
            shown(kept.of(written.mapNotNull { it.tag }, written.mapNotNull { it.universe })).associateBy { it.id }
        return ResponseEntity.ok(ids.map(byId::getValue))
    }

    override fun deleteDictionaryNote(id: Long): ResponseEntity<List<DictionaryNote>> {
        val note = kept.find(id) ?: throw NoSuchElementException("No note $id of a tag or a universe")
        kept.delete(id)
        return ResponseEntity.ok(shown(kept.of(listOfNotNull(note.tag), listOfNotNull(note.universe))))
    }

    /** The notes as the API shows them: a tag by its key and its name, a universe by its value. */
    private fun shown(rows: List<NoteRow>): List<DictionaryNote> {
        val names = tags.names(rows.mapNotNull { it.tag }.distinct())
        return rows.map { r ->
            DictionaryNote(
                id = r.id,
                text = r.text,
                agent = r.agent,
                saidAt = r.saidAt.atOffset(ZoneOffset.UTC),
                tag = r.tag?.let { NotedTag(tags.key(it), names.getValue(it)) },
                universe = r.universe?.let(universes::value),
                source = r.source,
            )
        }
    }
}
