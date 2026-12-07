package io.github.vlsergey.recommend4me.scenario.start

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.TwoSitesPlugins
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.scenario.application.ApplicationSteps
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
 * — the copies of the user's data zipped, the pages kept read again by the way of reading of their day (the start
 * itself is the application's step, `ApplicationSteps`).
 */
class StartSteps(
    private val folder: DataFolder,
    private val application: ApplicationSteps,
) {
    /** The plain copy of the user's data the scenario left in the folder of the backups. */
    private var copy: Path? = null

    /** The way of reading of the site of the tests changed by the scenario: changed back after it. */
    private var readsAnew = false

    @Given("a copy of the user's data a stop left unzipped")
    fun leftUnzipped() {
        val made = folder.backups.resolve("backup-" + STAMP.format(LocalDateTime.now()))
        made.resolve("sources/site").createDirectories()
        made.resolve("app.mv.db").writeText("the user's own data")
        made.resolve("sources/site/ratings.mv.db").writeText("grades")
        copy = made
    }

    /** From now on the site of the tests "alpha" reads the titles of its pages in capitals: a way of reading anew. */
    @Given("the site {string} of the tests reads its pages in another way since they were kept")
    fun readsAnew(source: String) {
        assertEquals("alpha", source)
        TwoSitesPlugins.Alpha.version = 2
        readsAnew = true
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

    /** The site of the tests reads its pages as before, every page kept read so again as the application starts. */
    @After
    fun readsAsBefore() {
        if (!readsAnew) return
        TwoSitesPlugins.Alpha.version = 1
        readsAnew = false
        application.startsAgain()
    }

    private companion object {
        /** The time a copy is named by, as the start names it. */
        val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}
