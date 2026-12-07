package io.github.vlsergey.recommend4me.scenario.draft

import io.cucumber.java.en.Given
import io.github.vlsergey.recommend4me.api.model.UniverseEntryBinding
import io.github.vlsergey.recommend4me.universe.EntryBindingsController
import io.github.vlsergey.recommend4me.universe.UniversesController

/**
 * THE DICTIONARY THE WORKS ARE DRAFTED BY, as the scenarios of the drafts begin it: nothing of a catalogue to draft by.
 * What a work is drafted of the site's words is read on its screen ([io.github.vlsergey.recommend4me.scenario.item]
 * `WorkScreenSteps`) and in its field ([io.github.vlsergey.recommend4me.scenario.universe] `WorkFieldSteps`).
 */
class DraftSteps(private val universes: UniversesController, private val bindings: EntryBindingsController) {
    /**
     * Every universe of an entry of the catalogue taken off it, as the user confirms it: nothing of the catalogue to
     * draft by — its universes share their characters.
     */
    @Given("no universe is of an entry of the catalogue {string}")
    fun noEntry(catalogue: String) =
        universes.listUniverses(null, null, null, null, null, null, 0, LIMIT).body!!.universes.forEach { u ->
            u.propertyEntries
                .filter { it.catalogue == catalogue }
                .forEach { bindings.bindUniverseEntry(UniverseEntryBinding(u.value, catalogue, it.entry, false, true)) }
        }

    companion object {
        /** The site of these scenarios: its works drafted of the dictionary alone. */
        const val SITE = "draftsite"

        /** A page of the universes holding every one of the application of the tests. */
        private const val LIMIT = 500
    }
}
