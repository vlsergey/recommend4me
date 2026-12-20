package io.github.vlsergey.recommend4me.linkage

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties
import kotlin.io.path.isRegularFile

enum class PluginDecision {
    EXIT,
    ONCE,
    ALWAYS,
    ALL,
    SKIP_VERSION,
    UNTIL_FIXED,
}

/** User decisions are independent of the evidence of successful validation. */
class PluginDecisions(data: Path) {
    private val path = data.resolve("plugin-decisions.properties")
    private val rules =
        Properties().apply {
            if (path.isRegularFile()) Files.newInputStream(path).use { load(it) }
        }

    @Synchronized
    fun saved(): Map<String, String> = rules.stringPropertyNames().sorted().associateWith { rules.getProperty(it) }

    @Synchronized
    fun forget(id: String) {
        if (rules.containsKey(id)) update(id, null)
    }

    internal fun remembered(id: String, version: String, failed: Boolean): PluginDecision? {
        val rule = rules.getProperty(id)
        return when {
            rule == "SKIP_VERSION $version" -> PluginDecision.SKIP_VERSION
            rule == "UNTIL_FIXED" && failed -> PluginDecision.UNTIL_FIXED
            rule == "ALWAYS" -> PluginDecision.ALWAYS
            else -> {
                if (rule != null) forget(id)
                if (rules.getProperty(ALL) == "ALL") PluginDecision.ALL else null
            }
        }
    }

    internal fun remember(id: String, version: String, choice: PluginDecision) {
        when (choice) {
            PluginDecision.ALL -> update(ALL, choice.name)
            PluginDecision.ALWAYS,
            PluginDecision.UNTIL_FIXED -> update(id, choice.name)
            PluginDecision.SKIP_VERSION -> update(id, "${choice.name} $version")
            PluginDecision.EXIT,
            PluginDecision.ONCE -> Unit
        }
    }

    private fun update(id: String, rule: String?) {
        val next = Properties().apply { putAll(rules) }
        if (rule == null) next.remove(id) else next.setProperty(id, rule)
        Files.createDirectories(path.parent)
        val temp = Files.createTempFile(path.parent, "plugin-decisions-", ".tmp")
        try {
            Files.newOutputStream(temp).use { next.store(it, "recommend4me plugin decisions") }
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            rules.clear()
            rules.putAll(next)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private companion object {
        const val ALL = "*"
    }
}
