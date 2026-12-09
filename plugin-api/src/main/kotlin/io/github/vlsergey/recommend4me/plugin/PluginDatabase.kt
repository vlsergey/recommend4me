package io.github.vlsergey.recommend4me.plugin

import org.jooq.DSLContext

/**
 * A DATABASE FILE OF A PLUGIN'S OWN, declared as a Spring bean: `<data>/<name>.mv.db`, opened by the application with
 * its own files, backed up at every start with the user's own data, closed at the stop. A new file is made by the
 * plugin's schema, `schema/<name>.sql` among its resources, its history begun at its last migration; a file there is
 * already, by its migrations, `db/<name>` among its resources — numbered as the application's own. The plugin reads and
 * writes it by [PluginDatabases]. Its rows name the application's works, tags and universes by their numbers, no key
 * across the files: the plugin moves them as a foreign key would, by the events the application tells of them.
 */
class PluginDatabase(val name: String)

/** The database files of the plugins ([PluginDatabase]), open, given by the application. */
fun interface PluginDatabases {
    /** The file of the plugin's database [name], open; failing of a name no plugin declared. */
    fun dsl(name: String): DSLContext
}
