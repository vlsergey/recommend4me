package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.capture.UserScriptController
import io.github.vlsergey.recommend4me.source.Stores
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.mock.web.MockHttpServletRequest

/** What the browser extension is told of the application, and the script of the iPad put together of its own. */
class ExtensionSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val userScript: UserScriptController,
) {
    private var script: String? = null

    /** What the extension asks as it starts: the pages of which sites to send, and where it is itself. */
    @Then("the extension asking what to send is told the pages of {string} and the folder of the extension")
    fun told(source: String) {
        val own = captures.getCapturePatterns().body!!.single { it.source == source }
        assertTrue(own.patterns.isNotEmpty(), "$own")
        val info = captures.getExtension().body!!
        val manifest = assertNotNull(info.manifest, "$info")
        assertTrue(Files.isRegularFile(Path.of(manifest)), manifest)
        assertTrue(info.version?.matches(Regex("[0-9]+([.][0-9]+)+")) == true, "$info")
    }

    /**
     * The pages sent last, the latest first, a row a page: its "site", its "work", whether it was "read" ("yes", "no")
     * and the "title" read of it.
     */
    @Then("the pages sent last are:")
    fun latest(rows: DataTable) {
        val pages = captures.recentCaptures().body!!
        rows.asMaps().forEachIndexed { k, row ->
            val (source, work) = row.getValue("site")!! to row.getValue("work")!!
            val page = pages[k]
            assertEquals(listOf(source, "https://$source.example/work/$work"), listOf(page.source, page.url))
            assertEquals(row["read"] == "yes", page.read, "$page")
            if (page.read) assertEquals(stores.source(source)?.items?.idOf(work), page.item, "$page")
            row["title"]?.let { assertEquals(it, page.title, "$page") }
        }
    }

    /**
     * A client at the address [client] asks at [host] for the script, the proxy's headers naming the address [address]:
     * believed of the proxy on this machine alone.
     */
    @When("a client at {string} asks for the script of the iPad at {string} naming the address {string}")
    fun scriptAsked(client: String, host: String, address: String) {
        val request = MockHttpServletRequest("GET", "/userscript/recommend4me.user.js")
        request.remoteAddr = client
        request.addHeader("Host", host)
        request.addHeader("X-Forwarded-Proto", address.substringBefore("://"))
        request.addHeader("X-Forwarded-Host", address.substringAfter("://"))
        script = userScript.userScript(request).body
    }

    @Then("the script calls the application at {string} and runs on the pages of {string}")
    fun scriptCalls(address: String, host: String) {
        val text = assertNotNull(script)
        assertTrue("const R4M_SERVER = \"$address\";" in text, text.take(SHOWN))
        assertTrue("// @match        *://$host/*" in text, text.take(SHOWN))
    }

    private companion object {
        /** The beginning of the script a failure shows: its header. */
        const val SHOWN = 2000
    }
}
