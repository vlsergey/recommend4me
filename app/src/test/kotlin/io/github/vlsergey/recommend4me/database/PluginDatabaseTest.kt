package io.github.vlsergey.recommend4me.database

import db.plugin.PluginCodeMigration
import io.github.vlsergey.recommend4me.BaseTest
import io.github.vlsergey.recommend4me.plugin.PluginDatabase
import java.net.JarURLConnection
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired

/**
 * THE DATABASE OF A PLUGIN IS MADE BY ITS SCHEMA AS BY ITS MIGRATIONS, AND DOCUMENTED AS IT IS ([PluginDatabase]), as
 * the application's own are ([SchemaTest], [SchemaDocsTest]): of every plugin of the tests' application declaring one,
 * a file made by every migration since the first (`db/<name>`) holds what `schema/<name>.sql` makes a new file of, and
 * `docs/database/<name>.md` of the plugin holds the diagram of its tables. Either one not changed with the migrations
 * fails here and is written anew in the plugin's folder, to be committed with them.
 */
class PluginDatabaseTest : BaseTest() {
    @Autowired lateinit var declared: List<PluginDatabase>

    @Autowired lateinit var databases: Databases

    @TempDir lateinit var folder: Path

    @Test
    fun `every plugin's database is made by its schema and documented as its migrations make it`() {
        assertTrue(declared.isNotEmpty(), "a plugin of the tests declares a database")
        val wrong = declared.flatMap { d ->
            val plugin = pluginFolder(d.name)
            val chained =
                Database(d.name, folder.resolve("chained-${d.name}"), d.name, code = code(d), bySchema = false).use {
                    Schema.versionLine(SchemaTest.lastVersion(it.dsl, "flyway_schema_history")) +
                        SchemaTest.script(it.dsl) to SchemaDocsTest().diagram(it.dsl)
                }
            Database(d.name, folder.resolve("made-${d.name}"), d.name).use {
                // The same statements: H2 writes the constraints in the order it numbered them
                if (SchemaTest.script(it.dsl).lines().sorted() != SchemaTest.statements(chained.first))
                    fail("A new file of ${d.name} made by its schema is not as its migrations leave it")
            }
            listOfNotNull(
                written(plugin.resolve("src/main/resources/schema/${d.name}.sql")) { chained.first },
                written(plugin.resolve("docs/database/${d.name}.md")) { withDiagram(it, chained.second) },
            )
        }
        if (wrong.isNotEmpty()) fail("Not as the plugins' migrations make them, written anew, commit them: $wrong")
    }

    /** The migrations of [d] written in code, as the application gives them ([Databases]). */
    private fun code(d: PluginDatabase) =
        d.migrations.map { PluginCodeMigration(it, databases.dictionaries.dsl, folder.resolve("data")) }

    /** The [file] as [made] makes it of what it holds; written so, and named, when it is not. */
    private fun written(file: Path, made: (String) -> String): Path? {
        val now = if (Files.exists(file)) Files.readString(file).replace("\r\n", "\n") else ""
        val wanted = made(now)
        if (now == wanted) return null
        Files.createDirectories(file.parent)
        Files.writeString(file, wanted)
        return file
    }

    /** The document [markdown] with its diagram the [diagram] of the tables the migrations make. */
    private fun withDiagram(markdown: String, diagram: String): String {
        val block = "```mermaid\n$diagram\n```"
        val found = MERMAID.find(markdown) ?: return markdown + (if (markdown.isEmpty()) "" else "\n") + block + "\n"
        val written = found.groupValues[1].lines().joinToString("\n") { it.trimEnd() }
        return if (written == diagram) markdown else markdown.replaceRange(found.range, block)
    }

    /**
     * The folder of the plugin whose resources hold the schema of [name]: its classes or its jar are in its `build`.
     */
    private fun pluginFolder(name: String): Path {
        val url = javaClass.classLoader.getResource("schema/$name.sql") ?: fail("No schema/$name.sql of a plugin")
        val location =
            if (url.protocol == "jar") Path.of((url.openConnection() as JarURLConnection).jarFileURL.toURI())
            else Path.of(url.toURI())
        var at: Path? = location
        while (at != null && at.fileName?.toString() != "build") at = at.parent
        return at?.parent ?: fail("The plugin of $location is not a project's build")
    }

    private companion object {
        /** The first Mermaid block of a document. */
        val MERMAID = Regex("```mermaid\n(.*?)\n```", RegexOption.DOT_MATCHES_ALL)
    }
}
