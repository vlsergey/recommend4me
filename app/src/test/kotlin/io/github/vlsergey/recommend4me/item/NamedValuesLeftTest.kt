package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.database.AppDatabase
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context
import org.junit.jupiter.api.io.TempDir

/**
 * The authors a source gave by their names, whose accounts it keyed before the names were keyed on a write, asked of
 * the queue by the migration (V12): of the names some item has, a name one key of the facet has — never a name of two
 * keys, a name no item has, a key of no name given — as a work the last run of the application left, with its keys.
 */
class NamedValuesLeftTest {
    @TempDir lateinit var folder: Path

    /** A source's file of what the migration reads of it: the items' authors and the authors' names. */
    private fun source(given: List<Pair<Long, String>>, names: Map<String, String>) =
        folder.resolve("ficbook").resolve("source").also { file ->
            DriverManager.getConnection("jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}", "sa", "")
                .use { c ->
                    c.createStatement().use { s ->
                        s.execute(
                            "CREATE TABLE item_facet (item_id BIGINT, facet VARCHAR, value_key VARCHAR, position INT)"
                        )
                        s.execute("CREATE INDEX item_facet_value ON item_facet (facet, value_key)")
                        s.execute("CREATE TABLE facet_value (facet VARCHAR, value_key VARCHAR, name VARCHAR)")
                        given.forEach { (item, key) ->
                            s.execute("INSERT INTO item_facet VALUES ($item, 'author', '$key', 0)")
                        }
                        names.forEach { (key, name) ->
                            s.execute("INSERT INTO facet_value VALUES ('author', '$key', '$name')")
                        }
                    }
                }
        }

    /** The application's database of the test's folder, given to [block] and closed after it. */
    private fun withApp(block: (AppDatabase) -> Unit) {
        val app = AppDatabase(DataFolder(folder.resolve("app").toString()))
        try {
            block(app)
        } finally {
            app.destroy()
        }
    }

    private fun migrated(c: Connection, facets: List<NamedFacetFile>) =
        V12__named_values_left(facets)
            .migrate(
                object : Context {
                    override fun getConfiguration(): Configuration = error("not read")

                    override fun getConnection(): Connection = c
                }
            )

    @Test
    fun `the keys of the names the items still have, one key of a name, asked of the queue as a work left`() {
        val file =
            source(
                listOf(1L to "name:Alice", 2L to "name:Alice", 3L to "name:Bob", 4L to "name:Eve", 5L to "401"),
                mapOf(
                    // One account of the name: keyed
                    "101" to "Alice",
                    // Two accounts of one name: neither
                    "201" to "Bob",
                    "202" to "Bob",
                    // No item has the name
                    "301" to "Carol",
                    // An account of no name given
                    "401" to "Dave",
                    // The name's own value is no account of it
                    "name:Eve" to "Eve",
                    "501" to "Eve",
                ),
            )
        withApp { app ->
            app.dsl.connectionResult { migrated(it, listOf(NamedFacetFile("ficbook", "author", "name:", file))) }

            val records = QueuedTasks(app)
            val left = records.left(TaskKind.KEY_NAMED_VALUES).single()
            assertEquals(Task(KeyedKind.KEY_NAMED_VALUES, source = "ficbook", facet = "author"), left.work)
            assertEquals(mapOf("items" to 1), left.reasons)
            assertEquals(setOf("101", "501"), records.wanted(left.work).toSet())
        }
    }

    @Test
    fun `a source of no file asks nothing`() {
        withApp { app ->
            val none = NamedFacetFile("ficbook", "author", "name:", folder.resolve("none").resolve("source"))
            app.dsl.connectionResult { migrated(it, listOf(none)) }
            assertEquals(emptyList(), QueuedTasks(app).left(TaskKind.KEY_NAMED_VALUES))
        }
    }
}
