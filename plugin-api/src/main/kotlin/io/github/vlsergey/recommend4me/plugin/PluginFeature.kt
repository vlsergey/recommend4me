package io.github.vlsergey.recommend4me.plugin

/**
 * A PLUGIN OF A FEATURE OF ITS OWN — one not every user needs, which the core neither knows of nor asks of (AGENTS.md):
 * declared as a Spring bean by the plugin's auto-configuration, and listed by the application to the web interface
 * (`GET /api/plugins`). Its [id] names all of it: the namespace of its words, `i18n/<id>.<language>.json` among its
 * resources; the paths of its own API, `/api/plugins/<id>/…`; the module of the web interface that shows it,
 * `frontend/src/plugins/<id>/`. Implemented by a class of the plugin, so its words are read by the plugin's own loader.
 */
interface PluginFeature {
    /** The plugin's id ("ai-notes"). */
    val id: String
}

/**
 * A TAB OF THE SCREEN OF A WORK a plugin adds (declared as a Spring bean): of the plugin [plugin] ([PluginFeature.id]),
 * its [key] the tab's component in the plugin's module of the web interface, [label] the key of its word in the
 * plugin's namespace. The screen shows it beside its own pages when that module is built into the interface.
 */
class WorkTab(val plugin: String, val key: String, val label: String)
