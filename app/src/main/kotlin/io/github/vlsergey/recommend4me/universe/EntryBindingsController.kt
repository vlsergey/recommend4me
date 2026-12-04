package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.api.UniverseEntryBindingsApi
import io.github.vlsergey.recommend4me.api.model.UniverseEntryBinding
import io.github.vlsergey.recommend4me.api.model.UniverseEntryRemoval
import io.github.vlsergey.recommend4me.api.model.UniverseInfo
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * A UNIVERSE BOUND TO AN ENTRY OF A CATALOGUE OR TAKEN OFF IT ([EntryBindings]), and what taking it off would take with
 * it, asked before (#38).
 */
@RestController
class EntryBindingsController(
    private val stores: Stores,
    private val bindings: EntryBindings,
    private val views: UniverseViews,
) : UniverseEntryBindingsApi {

    // A BOUNDARY: bound, the entry is read of the catalogue — a plugin calling its service, which may fail in any way
    @Suppress("TooGenericExceptionCaught")
    override fun bindUniverseEntry(universeEntryBinding: UniverseEntryBinding): ResponseEntity<UniverseInfo> {
        stores.withUniverses()
        val b = universeEntryBinding
        try {
            bindings.bindEntry(idOf(b.universe), UniverseKey(b.catalogue, b.entry), b.bound, b.confirmed)
        } catch (e: NoSuchElementException) {
            throw Refusal.NOT_IN_CATALOGUE.refuse(HttpStatus.NOT_FOUND, "${e.message}", "universe" to b.entry).apply {
                initCause(e)
            }
        } catch (e: Exception) {
            // Refused as it is — the removal not confirmed, no such universe —, the catalogue never asked
            throw e as? Refused ?: catalogueSilent(e)
        }
        return now(b.universe)
    }

    /** The universe [value] as it is now; 404 of no such universe. */
    private fun now(value: String): ResponseEntity<UniverseInfo> =
        ResponseEntity.ok(views.one(value) ?: throw noSuchUniverse(value))

    override fun getUniverseEntryRemoval(
        universe: String,
        catalogue: String,
        entry: String,
    ): ResponseEntity<UniverseEntryRemoval> {
        stores.withUniverses()
        val loss =
            try {
                bindings.removalOf(idOf(universe), UniverseKey(catalogue, entry))
            } catch (e: NoSuchElementException) {
                throw noSuchUniverse(universe).apply { initCause(e) }
            }
        return ResponseEntity.ok(
            UniverseEntryRemoval(
                removed = loss != null,
                characters = loss?.characters ?: 0,
                elsewhere = loss?.elsewhere ?: 0,
                answers = loss?.answers ?: 0,
                works = loss?.works ?: 0,
                names = loss?.names ?: 0,
                choices = loss?.choices ?: 0,
            )
        )
    }
}
