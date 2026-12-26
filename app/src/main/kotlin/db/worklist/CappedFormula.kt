package db.worklist

import io.github.vlsergey.recommend4me.database.DuckMigration
import java.sql.SQLException
import org.duckdb.DuckDBConnection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(CappedFormula::class.java)

/** Earlier indexes already limited interest, but allowed extreme grades to outweigh it. */
object CappedFormula : DuckMigration {
    override fun migrate(connection: DuckDBConnection, name: String) {
        connection.createStatement().use { s ->
            if (s.executeQuery("SELECT 1 FROM list_mark WHERE name = 'formula:capped'").use { it.next() }) return
            connection.autoCommit = false
            try {
                // A grade just above 10 can also round to 10 in the index. Keep its three significant digits.
                val changed =
                    s.executeUpdate(
                        """
                        UPDATE item SET expected = CASE WHEN prediction < 0 THEN 0
                            ELSE CAST(printf('%.3g', 10 * least(1.0, greatest(0.0, coalesce(interest, 1.0)))) AS DOUBLE)
                            END
                        WHERE prediction >= 10 OR (prediction < 0 AND interest IS NULL)
                        """
                            .trimIndent()
                    )
                s.execute("INSERT INTO list_mark (name, content) VALUES ('formula:capped', '1')")
                connection.commit()
                log.info("{}: updated the formula for {} items", name, changed)
            } catch (e: SQLException) {
                connection.rollback()
                throw e
            } finally {
                connection.autoCommit = true
            }
        }
    }
}
