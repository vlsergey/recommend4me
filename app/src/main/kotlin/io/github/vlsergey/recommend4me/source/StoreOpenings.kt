package io.github.vlsergey.recommend4me.source

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.database.Databases
import java.util.concurrent.ConcurrentHashMap
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * The files of a site opened, the application ready: what is checked of a site's data — what a stop left, what the
 * plugins declare otherwise than the last run did — checked of it ([SiteStoreOpenEvent]). A site's files are opened by
 * its type's: the type told before it.
 */
data class SiteStoreOpenEvent(val source: String)

/**
 * The files of a content type opened, the application ready: what is checked of a type's data — a model, a search or a
 * centre never made, an encoder other than the last run's — checked of it ([TypeStoreOpenEvent]).
 */
data class TypeStoreOpenEvent(val type: String)

/**
 * TELLS EVERY SITE AND TYPE OPENED, ONCE, as the application is ready: in the application every file is opened at the
 * start, and every site and type is told then, before the start is done — the checks of what their data say made as
 * they were made at the start; in the tests, whose files are opened as a scenario first asks of them (owner,
 * 2026-12-12: "a lazy mode, specially for the tests"), a site or a type is told as it is opened — in the background,
 * never on the thread that asked: that one may hold a transaction the checks would wait for.
 */
@Component
class StoreOpenings(
    private val databases: Databases,
    private val stores: Stores,
    private val events: ApplicationEventPublisher,
    private val background: Background,
) {
    /** The sites and the types told since the start, by their ids: each told once a start. */
    private val toldSites: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val toldTypes: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @EventListener(ApplicationReadyEvent::class)
    fun ready() {
        // A start: every site and type open told again
        toldSites.clear()
        toldTypes.clear()
        databases.whenOpened(
            site = { id -> background.start("siteOpened") { site(id) } },
            type = { id -> background.start("typeOpened") { type(id) } },
        )
        stores.types.filter { databases.typeOpen(it.id) }.forEach { type(it.id) }
        stores.sources.filter { databases.siteOpen(it.id) }.forEach { site(it.id) }
    }

    /** The site [id] told, its type before it. */
    private fun site(id: String) {
        type(stores.typeOf(id).id)
        if (toldSites.add(id)) events.publishEvent(SiteStoreOpenEvent(id))
    }

    private fun type(id: String) {
        if (toldTypes.add(id)) events.publishEvent(TypeStoreOpenEvent(id))
    }
}
