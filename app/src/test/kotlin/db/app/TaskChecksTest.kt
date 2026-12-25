package db.app

import java.sql.DriverManager
import java.sql.SQLException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.h2.api.ErrorCode
import org.h2.tools.RunScript

class TaskChecksTest {
    @Test
    fun `a pool may retire the connection that migrated a nonempty queue`() {
        val url = "jdbc:h2:mem:${UUID.randomUUID()}"
        DriverManager.getConnection(url, "sa", "").use { worker ->
            DriverManager.getConnection(url, "sa", "").use { migration ->
                fun apply(file: String) {
                    val script = checkNotNull(javaClass.getResourceAsStream("/db/app/$file.sql"))
                    script.bufferedReader().use { RunScript.execute(migration, it) }
                }
                apply("V21__task_rows")
                migration.createStatement().use {
                    it.executeUpdate(
                        "INSERT INTO task(what, scope, type_id, status, next_anchor) " +
                            "VALUES ('predictWorks', 'type', 'books', 'scheduled', CURRENT_TIMESTAMP)"
                    )
                }
                apply("V33__task_anchors")
                apply("V34__task_checks")
            }
            worker.createStatement().use { s ->
                assertEquals(1, s.executeUpdate("UPDATE task SET status='running' WHERE planned_since IS NOT NULL"))
                for (outcome in listOf("done", "failed", "givenUp")) {
                    assertEquals(1, s.executeUpdate("UPDATE task SET status='done', last_outcome='$outcome'"))
                }
                assertEquals(1, s.executeUpdate("UPDATE task SET status='scheduled', next_anchor='0.0'"))
                for (name in listOf("status", "last_outcome")) {
                    val error = assertFailsWith<SQLException> { s.executeUpdate("UPDATE task SET $name='invalid'") }
                    assertEquals(ErrorCode.CHECK_CONSTRAINT_VIOLATED_1, error.errorCode)
                }
            }
        }
    }
}
