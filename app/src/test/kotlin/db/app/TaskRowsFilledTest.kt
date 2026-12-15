package db.app

import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context

/**
 * The queue and the runs kept before the rows of the tasks made into them (V22): a work of a source given its type, the
 * works of the facets of one kind and source one row — the earliest anchor, the reasons summed, the first priority —, a
 * work of a source no longer installed left out; of the runs, the last one, and how long the last five not given up
 * took.
 */
class TaskRowsFilledTest {

    /** The application's database of the time of the migration: the queue, its runs, and the table of the tasks. */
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
                    "CREATE TABLE task_run (id BIGINT AUTO_INCREMENT PRIMARY KEY, kind_key VARCHAR(2000), " +
                        "what VARCHAR(100) NOT NULL, type_id VARCHAR(100), source_id VARCHAR(100), " +
                        "facet VARCHAR(300), " +
                        "item BIGINT, began TIMESTAMP WITH TIME ZONE NOT NULL, " +
                        "ended TIMESTAMP WITH TIME ZONE NOT NULL, " +
                        "reasons VARCHAR(4000) NOT NULL, failed BOOLEAN NOT NULL, given_up BOOLEAN NOT NULL, " +
                        "went_on BOOLEAN NOT NULL)"
                )
                s.execute(javaClass.classLoader.getResource("db/app/V21__task_rows.sql")!!.readText())
                s.execute(
                    "INSERT INTO queued_task VALUES " +
                        "('a', 'fitFieldModels', NULL, 'ficbook', 'tags', NULL, 7, TIMESTAMP '2026-12-15 10:05:00Z', " +
                        "TIMESTAMP '2026-12-15 10:00:00Z', 'answer=2', 'background'), " +
                        "('b', 'fitFieldModels', NULL, 'ficbook', 'genre', NULL, 8, " +
                        "TIMESTAMP '2026-12-15 10:06:00Z', " +
                        "TIMESTAMP '2026-12-15 09:00:00Z', 'answer=1,asked=1', 'asked'), " +
                        "('c', 'fitFieldModels', NULL, 'gone', NULL, NULL, 9, TIMESTAMP '2026-12-15 10:06:00Z', " +
                        "TIMESTAMP '2026-12-15 09:00:00Z', 'answer=1', 'asked')"
                )
                (1..7).forEach { i ->
                    s.execute(
                        "INSERT INTO task_run (what, type_id, began, ended, reasons, failed, given_up, went_on) " +
                            "VALUES ('predictWorks', 'books', TIMESTAMP '2026-12-15 10:0$i:00Z', " +
                            "TIMESTAMP '2026-12-15 10:0$i:0${i}Z', 'items=1', FALSE, ${i == 7}, FALSE)"
                    )
                }
            }
            block(c)
        }

    private fun migrated(c: Connection) =
        V22__task_rows_filled(mapOf("ficbook" to "books"))
            .migrate(
                object : Context {
                    override fun getConfiguration(): Configuration = error("not read")

                    override fun getConnection(): Connection = c
                }
            )

    @Test
    fun `a kind of work and what it is of become one row, of its plan and its last runs`() {
        withApp { c ->
            migrated(c)
            val rows =
                c.createStatement().use { s ->
                    s.executeQuery(
                            "SELECT what, scope, type_id, source_id, status, next_anchor, reasons, priority, " +
                                "last_outcome, durations FROM task ORDER BY what"
                        )
                        .use { r ->
                            buildList {
                                while (r.next()) add(
                                    (1..9).map { r.getString(it) } +
                                        (r.getArray(10).array as Array<*>).joinToString(",")
                                )
                            }
                        }
                }
            assertEquals(
                listOf(
                    listOf(
                        "fitFieldModels",
                        "source",
                        "books",
                        "ficbook",
                        "scheduled",
                        "2026-12-15 09:00:00+00",
                        "answer=3,asked=1",
                        "asked",
                        null,
                        "",
                    ),
                    listOf(
                        "predictWorks",
                        "type",
                        "books",
                        null,
                        "done",
                        null,
                        null,
                        null,
                        "givenUp",
                        "6000,5000,4000,3000,2000",
                    ),
                ),
                rows,
            )
        }
    }
}
