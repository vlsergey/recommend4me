package db.app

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

    /** The application's database of the time of the migration, of the queue alone, given to [block]. */
    private fun withApp(block: (Connection) -> Unit) =
        DriverManager.getConnection("jdbc:h2:mem:", "sa", "").use { c ->
            c.createStatement().use { s ->
                s.execute(
                    "CREATE TABLE queued_task (task_key VARCHAR(2000) PRIMARY KEY, what VARCHAR(100) NOT NULL, " +
                        "type_id VARCHAR(100), source_id VARCHAR(100), facet VARCHAR(300), item BIGINT, " +
                        "plan_no BIGINT NOT NULL, due TIMESTAMP WITH TIME ZONE NOT NULL, " +
                        "since TIMESTAMP WITH TIME ZONE NOT NULL, reasons VARCHAR(4000) NOT NULL, " +
                        "priority VARCHAR(20) NOT NULL)"
                )
                s.execute(
                    "CREATE TABLE queued_key (task_key VARCHAR(2000), item_key VARCHAR(1000), " +
                        "PRIMARY KEY (task_key, item_key))"
                )
            }
            block(c)
        }

    /** The works of the queue as kept: of every one, its kind, source, facet and reasons. */
    private fun queued(c: Connection): List<List<String?>> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT what, source_id, facet, reasons FROM queued_task").use { r ->
                buildList { while (r.next()) add((1..4).map(r::getString)) }
            }
        }

    /** The keys kept with the works of the queue. */
    private fun keys(c: Connection): Set<String> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT item_key FROM queued_key").use { r ->
                buildSet { while (r.next()) add(r.getString(1)) }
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
        withApp { c ->
            migrated(c, listOf(NamedFacetFile("ficbook", "author", "name:", file)))
            assertEquals(listOf(listOf("keyNamedValues", "ficbook", "author", "items=1")), queued(c))
            assertEquals(setOf("101", "501"), keys(c))
        }
    }

    @Test
    fun `a source of no file asks nothing`() {
        withApp { c ->
            val none = NamedFacetFile("ficbook", "author", "name:", folder.resolve("none").resolve("source"))
            migrated(c, listOf(none))
            assertEquals(emptyList(), queued(c))
        }
    }
}
