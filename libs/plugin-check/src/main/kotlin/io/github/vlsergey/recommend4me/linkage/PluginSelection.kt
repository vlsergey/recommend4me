package io.github.vlsergey.recommend4me.linkage

import java.net.URLClassLoader
import java.nio.file.Path
import kotlin.io.path.name

class Incompatibility(val plugin: String, val version: String, val details: String)

/**
 * One folder is one plugin. Dropping a folder can reveal another copy of its shared dependencies. Build the runtime
 * loader from the remaining folders and check the resulting class path again.
 */
class PluginSelection(
    private val data: Path,
    private val api: List<Path>,
    private val parent: ClassLoader,
    private val provided: Set<String>,
) {
    private val decisions = PluginDecisions(data)
    private val once = mutableSetOf<Path>()
    private val excluded = mutableSetOf<Path>()
    private val log = System.getLogger(PluginSelection::class.java.name)

    fun select(jars: List<Path>, ask: (Incompatibility) -> PluginDecision): URLClassLoader? {
        while (true) {
            val taken = provided.toMutableSet()
            val selected = jars.filter { it.parent !in excluded && taken.add(it.name) }
            val loader = URLClassLoader("plugins", selected.map { it.toUri().toURL() }.toTypedArray(), parent)
            var keep = false
            try {
                val results = PluginValidation.scan(data, api, selected, loader)
                log.log(System.Logger.Level.INFO, "Plugin compatibility: ${results.count { it.checked }} JARs checked")
                val before = excluded.size
                for ((folder, files) in results.groupBy { it.path.parent }) {
                    if (!decide(folder, files, ask)) return null
                    if (excluded.size != before) break
                }
                if (excluded.size == before) {
                    keep = true
                    return loader
                }
            } finally {
                if (!keep) loader.close()
            }
        }
    }

    private fun decide(folder: Path, files: List<InspectedJar>, ask: (Incompatibility) -> PluginDecision): Boolean {
        val id = folder.name
        val version = (files.firstOrNull { it.path.name.startsWith("recommend4me-$id-") } ?: files.first()).hash
        val problems = files.mapNotNull { it.error?.message }
        val remembered = decisions.remembered(id, version, problems.isNotEmpty())
        val decision =
            when {
                remembered != null -> remembered
                problems.isEmpty() || folder in once -> return true
                else ->
                    ask(Incompatibility(id, version, problems.joinToString("\n"))).also {
                        decisions.remember(id, version, it)
                    }
            }
        when (decision) {
            PluginDecision.EXIT -> Unit
            PluginDecision.ONCE -> once.add(folder)
            PluginDecision.SKIP_VERSION,
            PluginDecision.UNTIL_FIXED -> excluded.add(folder)
            PluginDecision.ALWAYS,
            PluginDecision.ALL -> Unit
        }
        if (problems.isNotEmpty() || folder in excluded) {
            log.log(System.Logger.Level.WARNING, "Plugin $id ($decision) ${problems.joinToString()}")
        }
        return decision != PluginDecision.EXIT
    }
}
