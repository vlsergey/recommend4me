package io.github.vlsergey.recommend4me.scenario.start

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.folder.DataFolder
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipFile
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The application started again, as the user starts it after a stop: ready, it does what the data its last run left say
 * — the copies of the user's data zipped (the start itself is the application's step, `ApplicationSteps`).
 */
class StartSteps(private val folder: DataFolder) {
    /** The plain copy of the user's data the scenario left in the folder of the backups. */
    private var copy: Path? = null

    @Given("a copy of the user's data a stop left unzipped")
    fun leftUnzipped() {
        val made = folder.backups.resolve("backup-" + STAMP.format(LocalDateTime.now()))
        made.resolve("sources/site").createDirectories()
        made.resolve("app.mv.db").writeText("the user's own data")
        made.resolve("sources/site/ratings.mv.db").writeText("grades")
        copy = made
    }

    @Then("the copy is zipped among the backups, its plain copy gone")
    fun zipped() {
        val plain = copy!!
        val zip = plain.resolveSibling(plain.fileName.toString() + ".zip")
        assertTrue(!plain.exists(), "the plain copy is gone")
        ZipFile(zip.toFile()).use { archive ->
            assertEquals(
                setOf("app.mv.db", "sources/site/ratings.mv.db"),
                archive.entries().asSequence().map { it.name }.toSet(),
            )
        }
        Files.delete(zip)
    }

    private companion object {
        /** The time a copy is named by, as the start names it. */
        val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}
