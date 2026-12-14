package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.character.CharacterMerges
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Clock
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(EntryReading::class.java)

/** How long after the catalogue did not answer of an entry it is asked again after a start. */
private val ASKED_AGAIN: Duration = Duration.ofDays(1)

/** An entry a catalogue found, and the universe it is bound to when the dictionary has it ([bound]). */
class FoundUniverse(val catalogue: String, val entry: UniverseEntry, val bound: String?)

/**
 * THE ENTRIES OF THE CATALOGUE AS THE CATALOGUE GIVES THEM, kept in the dictionary: what it finds by a name ([search]),
 * an entry read and kept — with the characters and whatever else it says is in it, each with its classes, when a
 * universe bound to it reads them ([read]) — and the entries asked in other languages or for other statements than now
 * asked again after the start ([askInNewLanguages]).
 */
@Component
class EntryReading(
    private val stores: Stores,
    private val plugins: Plugins,
    private val events: ApplicationEventPublisher,
    private val merges: CharacterMerges,
    private val background: Background,
    private val clock: Clock,
    /** The languages the names of universes and characters are asked in, the user's first. */
    @Value("\${recommend4me.languages:ru,en}") private val languages: List<String>,
) {
    private fun universes(): UniverseRepository =
        stores.types.firstOrNull { it.type.universes }?.universes
            ?: throw NoSuchElementException("No type has universes")

    private fun catalogue(id: String): UniverseCatalogue =
        plugins.catalogues.firstOrNull { it.id == id } ?: throw NoSuchElementException("No catalogue $id")

    /**
     * What every catalogue finds by [query]: the user picks among them. A catalogue that does not answer is left out
     * while another answers; none answering, the failure of the first is thrown.
     */
    fun search(query: String): List<FoundUniverse> {
        val entries = universes().fandoms.entries
        val answered = plugins.catalogues.associateWith { c -> foundIn(c, query) }
        if (answered.values.none { it.isSuccess }) answered.values.firstOrNull()?.getOrThrow()
        // The universe each one found is bound to, by the key of its entry: not the whole dictionary
        return answered.entries.flatMap { (c, found) ->
            found.getOrDefault(emptyList()).map {
                FoundUniverse(
                    c.id,
                    it,
                    entries.fandomsOf(UniverseKey(c.id, it.id)).minOrNull()?.let(FandomRepository::value),
                )
            }
        }
    }

    /**
     * What the catalogue [c] finds by [query], or why it found nothing. A BOUNDARY: a catalogue is a plugin asking its
     * service, which may fail in any way — logged, the other catalogues answer still.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun foundIn(c: UniverseCatalogue, query: String): Result<List<UniverseEntry>> =
        try {
            Result.success(c.findUniverses(query, languages))
        } catch (e: Exception) {
            log.warn("The catalogue {} did not answer the search of '{}': {}", c.id, query, e.message)
            Result.failure(e)
        }

    /**
     * The entry [key] read of its catalogue and kept — with its characters as the catalogue gives them now when
     * [characters], else with none read: those kept before stay.
     */
    fun read(key: UniverseKey, characters: Boolean) {
        val universes = universes()
        val catalogue = catalogue(key.catalogue)
        val properties = wantedProperties(key.catalogue)
        val entry =
            catalogue.universe(key.id, languages, properties)
                ?: throw NoSuchElementException("${key.catalogue} has no ${key.id}")
        if (!characters) {
            universes.saveEntry(key.catalogue, entry, properties, Instant.now())
            log.info("The entry {} ({}) read, its characters not", entry.name, key.value)
            return
        }
        val read = catalogue.characters(key.id, languages, properties)
        val classes = catalogue.classes(read.flatMap { it.classes }.toSet(), languages)
        merges.told(universes.save(key.catalogue, entry, read, classes, properties, Instant.now()))
        universes.cast.remakeOfEntry(key)
        val stored = universes.findEntry(key.catalogue, key.id)!!
        log.info(
            "The entry {} ({}) has {} entries of {} classes, {} of them kept as characters",
            entry.name,
            key.value,
            read.size,
            classes.size,
            stored.characters,
        )
    }

    /**
     * The statements of the catalogue's characters every plugin wants
     * ([Source.catalogueProperties][io.github.vlsergey.recommend4me.source.Source.catalogueProperties]).
     */
    private fun wantedProperties(catalogueId: String): Set<String> =
        plugins.sources.flatMap { it.catalogueProperties[catalogueId].orEmpty() }.toSet()

    /**
     * The entries asked of their catalogue in other languages than the user's now — or before the texts were kept by
     * language — or for other statements of their characters than the plugins want now, asked again, one by one, in the
     * background — with their characters when a universe bound to them reads them: their names and descriptions are
     * then there in every language of the user, and their characters' statements the plugins'.
     */
    @Suppress("TooGenericExceptionCaught")
    @EventListener(ApplicationReadyEvent::class)
    fun askInNewLanguages() {
        if (stores.types.none { it.type.universes }) return
        val universes = universes()
        // Of the entries the catalogue did not answer of, those it failed on a day ago and more (#16): an entry too
        // large for it fails every time, and was asked again at every start
        val failedBefore = clock.instant().minus(ASKED_AGAIN)
        val stale =
            plugins.catalogues.flatMap { c ->
                universes.askedAgain.askedOtherwise(c.id, languages, wantedProperties(c.id), failedBefore)
            }
        if (stale.isEmpty()) return
        background.start("universes-languages") {
            stale.forEach { key ->
                try {
                    read(key, universes.fandoms.entries.charactersRead(key))
                    events.publishEvent(UniverseChangeEvent)
                } catch (e: Exception) {
                    // A BOUNDARY: an entry asked again of its catalogue's plugin and service in the
                    // background may fail in any way; the failure is logged and the next entry asked
                    log.warn("The entry {} was not asked again in {}: {}", key.value, languages, e.message)
                    universes.askedAgain.failed(key, clock.instant(), e.message ?: e.javaClass.name)
                }
            }
        }
    }
}
