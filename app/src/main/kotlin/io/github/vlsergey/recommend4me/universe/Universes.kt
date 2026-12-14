package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterMerges
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(Universes::class.java)

/**
 * THE UNIVERSES AND THE ENTRIES OF THE CATALOGUE THEY ARE BOUND TO, every content type's: an entry made a universe or
 * bound to one, a universe's characters read or not, the user's words on the entries' names, classes and characters.
 * The catalogue is asked only when the user asks — an entry bound, a universe's characters turned on or read again —
 * and what it answered is kept ([EntryReading]).
 *
 * The names of the universes and of their characters are the names of the values of the facets "universe" and
 * "characters" in every source of every type that has universes, so the works name them as any value of a facet.
 */
@Service
class Universes(
    private val stores: Stores,
    private val reading: EntryReading,
    private val events: ApplicationEventPublisher,
    private val merges: CharacterMerges,
) {
    /** The one dictionary of the types that have universes. */
    private class Scope(val universes: UniverseRepository) {
        val fandoms: FandomRepository
            get() = universes.fandoms
    }

    private fun scope(): Scope {
        val first =
            stores.types.firstOrNull { it.type.universes } ?: throw NoSuchElementException("No type has universes")
        return Scope(first.universes)
    }

    /**
     * The entry of the catalogue as a universe: the universe bound to it — the first, of several — or a new one of it
     * whose characters are read; the entry read again of the catalogue. Its id.
     */
    fun add(catalogueId: String, id: String): Long {
        val scope = scope()
        val key = UniverseKey(catalogueId, id)
        val bound = scope.fandoms.entries.fandomsOf(key).minOrNull()
        if (bound != null) {
            readOf(bound)
            return bound
        }
        reading.read(key, true)
        val now = Instant.now()
        val made =
            scope.fandoms.transaction { f -> f.create(now, characters = true).also { f.entries.bind(it, key, now) } }
        scope.universes.cast.remake(listOf(made))
        log.info("The entry {} made the universe {}, its characters read", key.value, made)
        dictionaryChanged()
        return made
    }

    /**
     * Whether the characters of the entries of the universe [fandom] are read and given to its works; turned on, its
     * entries and their characters read of the catalogue now. Turned off, the characters kept stay, given to none.
     */
    fun readCharacters(fandom: Long, read: Boolean) {
        val scope = scope()
        scope.fandoms.rowsOf(listOf(fandom))[fandom] ?: throw NoSuchElementException("No universe $fandom")
        scope.fandoms.characters(fandom, read)
        log.info("The characters of the universe {} {}", fandom, if (read) "read" else "no more read")
        scope.universes.cast.remake(listOf(fandom))
        if (read) readOf(fandom) else dictionaryChanged()
    }

    /** The entries of the universe [fandom] read again of the catalogue, their characters too when it reads them. */
    fun readOf(fandom: Long) {
        val scope = scope()
        scope.fandoms.rowsOf(listOf(fandom))[fandom] ?: throw NoSuchElementException("No universe $fandom")
        scope.fandoms.entries.of(fandom).forEach { key ->
            reading.read(key, scope.fandoms.entries.charactersRead(key))
        }
        dictionaryChanged()
    }

    /**
     * The name the user gives an entry or a character of [catalogue] ([id]) over the catalogue's — shown everywhere in
     * its place, read in the texts as one more name of it; null or blank takes it back. A character is named in every
     * entry it is in.
     */
    fun setLocalName(catalogueId: String, id: String, name: String?) {
        val scope = scope()
        scope.universes.names.setLocalName(catalogueId, id, name, Instant.now())
        scope.fandoms.entries.entryRenamed(UniverseKey(catalogueId, id))
        scope.universes.cast.remakeOfNamed(catalogueId, id)
        log.info(
            "{} named {}",
            UniverseFacet.valueOf(catalogueId, id),
            name?.trim()?.takeIf { it.isNotEmpty() } ?: "as the catalogue names it",
        )
        dictionaryChanged()
    }

    /** The user's word on a class of the entry's entries — kept, left out, or null: as the catalogue says. */
    fun chooseClass(catalogueId: String, id: String, cls: String, included: Boolean?) {
        val scope = scope()
        scope.universes.findEntry(catalogueId, id) ?: throw NoSuchElementException("No entry $catalogueId:$id")
        scope.universes.entries.chooseClass(catalogueId, id, cls, included)
        merges.told(scope.universes.sameness.decide(UniverseKey(catalogueId, id)))
        scope.universes.cast.remakeOfEntry(UniverseKey(catalogueId, id))
        dictionaryChanged()
    }

    /** The user's word on one entry of the entry — kept, left out, or null: as its classes say. */
    fun chooseEntry(catalogueId: String, id: String, character: String, included: Boolean?) {
        val scope = scope()
        scope.universes.findEntry(catalogueId, id) ?: throw NoSuchElementException("No entry $catalogueId:$id")
        scope.universes.entries.chooseEntry(catalogueId, id, character, included)
        merges.told(scope.universes.sameness.decide(UniverseKey(catalogueId, id)))
        scope.universes.cast.remakeOfEntry(UniverseKey(catalogueId, id))
        dictionaryChanged()
    }

    /**
     * The user's word on the pair of one character the entry [character] of the entry is of (#158): [main] — either of
     * the two — is the character, the other merged into it; null, they are two characters.
     */
    fun chooseSame(catalogueId: String, id: String, character: String, main: String?) {
        val scope = scope()
        scope.universes.findEntry(catalogueId, id) ?: throw NoSuchElementException("No entry $catalogueId:$id")
        merges.told(scope.universes.sameness.choose(UniverseKey(catalogueId, id), character, main))
        scope.universes.cast.remakeOfEntry(UniverseKey(catalogueId, id))
        log.info("{}: {} said {}", UniverseKey(catalogueId, id).value, character, main?.let { "one with $it" } ?: "two")
        dictionaryChanged()
    }

    /** The user's word on the pair of the entry [character] of the entry taken back: as the catalogue says. */
    fun resetSame(catalogueId: String, id: String, character: String) {
        val scope = scope()
        scope.universes.findEntry(catalogueId, id) ?: throw NoSuchElementException("No entry $catalogueId:$id")
        merges.told(scope.universes.sameness.reset(UniverseKey(catalogueId, id), character))
        scope.universes.cast.remakeOfEntry(UniverseKey(catalogueId, id))
        dictionaryChanged()
    }

    /**
     * The user's word on the version [character] of the entry and its original: [one] character, the version merged
     * into it, or two; null takes the word back — as the catalogue says.
     */
    fun chooseOriginal(catalogueId: String, id: String, character: String, one: Boolean?) {
        val scope = scope()
        scope.universes.findEntry(catalogueId, id) ?: throw NoSuchElementException("No entry $catalogueId:$id")
        merges.told(scope.universes.sameness.chooseVersion(UniverseKey(catalogueId, id), character, one))
        scope.universes.cast.remakeOfEntry(UniverseKey(catalogueId, id))
        log.info(
            "{}: the version {} said {}",
            UniverseKey(catalogueId, id).value,
            character,
            one?.let { if (it) "one with its original" else "a character of its own" } ?: "as the catalogue says",
        )
        dictionaryChanged()
    }

    /** The dictionary is what the model chooses from: what reads it is worked out again ([UniverseChangeEvent]). */
    private fun dictionaryChanged() = events.publishEvent(UniverseChangeEvent)
}
