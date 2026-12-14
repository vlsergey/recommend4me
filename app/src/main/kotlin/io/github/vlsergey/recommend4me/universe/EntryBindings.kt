package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.character.CharacterMerges
import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(EntryBindings::class.java)

/**
 * A UNIVERSE BOUND TO AN ENTRY OF A CATALOGUE, OR TAKEN OFF IT: bound, the entry read of the catalogue; taken off its
 * last universe, the entry leaves the dictionary with what it takes ([EntryRemoval]) — only as the user confirmed it,
 * told first how much (#38).
 */
@Service
class EntryBindings(
    private val stores: Stores,
    private val reading: EntryReading,
    private val events: ApplicationEventPublisher,
    private val merges: CharacterMerges,
) {
    /** The one dictionary of the types that have universes. */
    private fun dictionary(): UniverseRepository =
        stores.types.firstOrNull { it.type.universes }?.universes
            ?: throw NoSuchElementException("No type has universes")

    /**
     * The universe [fandom] bound to the entry [key] — read of the catalogue now, its characters too when a universe
     * bound to it reads them — or the binding taken back: an entry bound to no universe then is taken out of the
     * dictionary with all it takes ([EntryRemoval]) — the user [confirmed] it, having seen how much ([removalOf]) —,
     * refused unconfirmed (#38). The versions of the characters of the universe's entries merged into their originals
     * anew, now of other entries ([CharacterSameness.decide]).
     */
    fun bindEntry(fandom: Long, key: UniverseKey, bound: Boolean, confirmed: Boolean) {
        val dictionary = dictionary()
        val row =
            dictionary.fandoms.rowsOf(listOf(fandom))[fandom] ?: throw NoSuchElementException("No universe $fandom")
        if (bound) {
            reading.read(key, row.characters || dictionary.fandoms.entries.charactersRead(key))
            dictionary.fandoms.entries.bind(fandom, key, Instant.now())
            merges.told(dictionary.sameness.decide(key))
        } else {
            unbind(dictionary, fandom, key, confirmed)
            (dictionary.fandoms.entries.of(fandom) + key).forEach { merges.told(dictionary.sameness.decide(it)) }
        }
        dictionary.cast.remake((dictionary.fandoms.entries.fandomsOf(key) + fandom).distinct())
        log.info("The universe {} {} the entry {}", fandom, if (bound) "bound to" else "no more bound to", key.value)
        // The dictionary is what the model chooses from: what reads it is worked out again
        events.publishEvent(UniverseChangeEvent)
    }

    /**
     * What taking the universe [fandom] off the entry [key] takes with it: of an entry bound to it alone — taken out of
     * the dictionary then —, its characters, the user's answers on them and the rest ([EntryLoss]); of one another
     * universe is bound to as well, nothing.
     */
    fun removalOf(fandom: Long, key: UniverseKey): EntryLoss? {
        val dictionary = dictionary()
        dictionary.fandoms.rowsOf(listOf(fandom))[fandom] ?: throw NoSuchElementException("No universe $fandom")
        return if (removes(dictionary, fandom, key)) dictionary.removal.loss(key) else null
    }

    /** Whether taking the universe [fandom] off the entry [key] takes the entry out of the dictionary. */
    private fun removes(dictionary: UniverseRepository, fandom: Long, key: UniverseKey) =
        dictionary.fandoms.entries.fandomsOf(key) == listOf(fandom)

    private fun unbind(dictionary: UniverseRepository, fandom: Long, key: UniverseKey, confirmed: Boolean) {
        val removes = removes(dictionary, fandom, key)
        if (removes && !confirmed)
            throw Refusal.ENTRY_REMOVAL_UNCONFIRMED.refuse(
                HttpStatus.CONFLICT,
                "Taking the universe $fandom off ${key.value} takes the entry out of the dictionary: not confirmed",
                "entry" to key.value,
            )
        dictionary.fandoms.entries.unbind(fandom, key)
        if (!removes) return
        val loss = dictionary.removal.loss(key)
        val touched = dictionary.removal.remove(key)
        log.info("The entry {} taken out of the dictionary, as confirmed: {}", key.value, loss)
        touched.forEach { (source, items) -> events.publishEvent(WorkChangeEvent(source, items)) }
    }
}
