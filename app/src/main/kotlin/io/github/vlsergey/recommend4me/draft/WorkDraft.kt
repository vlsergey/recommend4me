package io.github.vlsergey.recommend4me.draft

import io.github.vlsergey.recommend4me.universe.CharacterDraft
import io.github.vlsergey.recommend4me.universe.LayerDraft
import io.github.vlsergey.recommend4me.universe.PairingDraft
import io.github.vlsergey.recommend4me.universe.UniverseDraft
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * A VALUE A WORK IS DRAFTED, before the user says anything: of the [facet], the value [key] — of a facet of tags, a tag
 * by its number, of the universes a universe, of the characters a character, of the pairings a pair of them, by their
 * numbers — read from the site's value [from], as written. Of a source's drafts of the layer
 * ([io.github.vlsergey.recommend4me.universe.LayerDraft]) and the tags drafted of the site's tags ([TagDrafts]) alike;
 * made as the works are read ([WorkDrafts]), never kept.
 */
data class WorkDraft(val facet: String, val key: ValueKey, val from: String)

/** The value this draft of a source's is: a universe, a character, a pairing, by their numbers. */
fun LayerDraft.value(): ValueKey =
    when (this) {
        is UniverseDraft -> ValueKey.Universe(universe)
        is CharacterDraft -> ValueKey.Character(character)
        is PairingDraft -> ValueKey.Pairing(a, b)
    }
