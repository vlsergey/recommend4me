package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.UniverseEntriesApi
import io.github.vlsergey.recommend4me.api.model.CharacterInfo
import io.github.vlsergey.recommend4me.api.model.CharacterRef
import io.github.vlsergey.recommend4me.api.model.FoundUniverse as ApiFoundUniverse
import io.github.vlsergey.recommend4me.api.model.Inclusion
import io.github.vlsergey.recommend4me.api.model.LocalName
import io.github.vlsergey.recommend4me.api.model.UniverseClassInfo
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/** The user's word on a class or an entry of an entry ([choose]) answered; 404 when there is no such entry. */
internal fun chosen(choose: () -> Unit): ResponseEntity<Unit> {
    try {
        choose()
    } catch (e: NoSuchElementException) {
        throw Refusal.NO_SUCH_UNIVERSE.refuse(HttpStatus.NOT_FOUND, "No such entry in the dictionary: ${e.message}")
            .apply { initCause(e) }
    }
    return ResponseEntity.noContent().build()
}

/**
 * THE ENTRIES OF THE CATALOGUE THE UNIVERSES ARE BOUND TO: what the catalogue finds by a name, the entries' characters
 * and classes, the names the user gives the entries and the characters, and the user's words on what is kept.
 */
@RestController
class UniverseEntriesController(
    private val stores: Stores,
    private val universes: Universes,
    private val reading: EntryReading,
) : UniverseEntriesApi {

    // A BOUNDARY: the catalogues are plugins calling their services, which may fail in any way; whatever they throw
    // is answered as the catalogue silent (502)
    @Suppress("TooGenericExceptionCaught")
    override fun searchUniverses(query: String): ResponseEntity<List<ApiFoundUniverse>> {
        stores.withUniverses()
        val found =
            try {
                reading.search(query.trim())
            } catch (e: Exception) {
                throw catalogueSilent(e)
            }
        return ResponseEntity.ok(
            found.map {
                ApiFoundUniverse(
                    catalogue = it.catalogue,
                    universe = it.entry.id,
                    name = it.entry.name,
                    url = it.entry.url,
                    added = it.bound != null,
                    description = it.entry.description,
                    bound = it.bound,
                )
            }
        )
    }

    override fun listCharacters(catalogue: String, universe: String): ResponseEntity<List<CharacterInfo>> {
        val dictionary = stores.withUniverses().first().universes
        val entries = dictionary.entries.of(catalogue, universe)
        // The originals of the versions by the names they are shown by, of whichever entry of the dictionary they are
        val originals =
            dictionary.names.entryNamesOf(
                entries.mapNotNull { e -> e.same.original?.let { UniverseKey(catalogue, it) } }
            )
        // The characters the entries' characters are merged into, by their names
        val mains = entries.mapNotNull { it.main }.distinct().map(Long::toString)
        val mainNames = if (mains.isEmpty()) emptyMap() else dictionary.names.characterNames(mains)
        return ResponseEntity.ok(
            entries.map { e ->
                val c = e.character
                CharacterInfo(
                    character = c.id,
                    value = e.value.orEmpty(),
                    number = e.number,
                    names = c.names,
                    spellings = NameSpellings.of(c.names),
                    url = c.url,
                    classes = c.classes,
                    included = e.included,
                    description = c.description,
                    choice = e.choice,
                    localName = e.localName,
                    sameAs = e.same.sameAs,
                    main = e.same.main,
                    sameChosen = e.same.sameAs?.let { e.same.chosen != null },
                    original = e.same.original,
                    originalName = e.same.original?.let { originals[UniverseKey(catalogue, it)]?.first },
                    originalChosen = e.same.original?.let { e.same.originalChosen != null },
                    mergedInto =
                        e.main?.let { CharacterRef(number = it, name = mainNames.getValue(it.toString()).first) },
                )
            }
        )
    }

    override fun nameUniverseEntry(catalogue: String, entry: String, localName: LocalName): ResponseEntity<Unit> {
        stores.withUniverses()
        universes.setLocalName(catalogue, entry, localName.name)
        return ResponseEntity.noContent().build()
    }

    override fun listUniverseClasses(catalogue: String, universe: String): ResponseEntity<List<UniverseClassInfo>> =
        ResponseEntity.ok(
            stores.withUniverses().first().universes.entries.classes(catalogue, universe).map {
                UniverseClassInfo(
                    propertyClass = it.id,
                    name = it.name,
                    character = it.character,
                    count = it.entries,
                    included = it.included,
                    choice = it.choice,
                )
            }
        )

    override fun chooseUniverseClass(
        catalogue: String,
        universe: String,
        propertyClass: String,
        inclusion: Inclusion,
    ): ResponseEntity<Unit> = chosen { universes.chooseClass(catalogue, universe, propertyClass, inclusion.included) }

    override fun resetUniverseClass(catalogue: String, universe: String, propertyClass: String): ResponseEntity<Unit> =
        chosen {
            universes.chooseClass(catalogue, universe, propertyClass, null)
        }

    override fun chooseUniverseEntry(
        catalogue: String,
        universe: String,
        character: String,
        inclusion: Inclusion,
    ): ResponseEntity<Unit> = chosen { universes.chooseEntry(catalogue, universe, character, inclusion.included) }

    override fun resetUniverseEntry(catalogue: String, universe: String, character: String): ResponseEntity<Unit> =
        chosen {
            universes.chooseEntry(catalogue, universe, character, null)
        }
}
