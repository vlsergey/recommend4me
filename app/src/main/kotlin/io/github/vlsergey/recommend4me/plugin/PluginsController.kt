package io.github.vlsergey.recommend4me.plugin

import io.github.vlsergey.recommend4me.api.PluginsApi
import io.github.vlsergey.recommend4me.api.model.PluginInfo
import io.github.vlsergey.recommend4me.api.model.PluginWorkTab
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

/**
 * THE PLUGINS OF FEATURES OF THEIR OWN, listed to the web interface: each by its id, with the tabs it adds to the
 * screen of a work. The interface shows what it holds a module of; the core asks nothing of what they are.
 */
@RestController
class PluginsController(private val plugins: Plugins) : PluginsApi {
    override fun listPlugins(): ResponseEntity<List<PluginInfo>> =
        ResponseEntity.ok(
            plugins.features.map { f ->
                PluginInfo(
                    f.id,
                    plugins.workTabs.filter { it.plugin == f.id }.map { PluginWorkTab(it.key, it.label) },
                )
            }
        )
}
