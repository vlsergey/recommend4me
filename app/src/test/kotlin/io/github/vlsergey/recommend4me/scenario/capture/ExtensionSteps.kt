package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.SitePlugins.SiteSource
import io.github.vlsergey.recommend4me.api.model.CapturePatterns
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.capture.UserScriptController
import io.github.vlsergey.recommend4me.source.Stores
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.mock.web.MockHttpServletRequest

/** What the browser extension is told of the application, and the script of the iPad put together of its own. */
class ExtensionSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val userScript: UserScriptController,
) {
    private var patterns: List<CapturePatterns> = emptyList()
    private var script: String? = null

    @When("the extension asks which pages to send")
    fun asked() {
        patterns = captures.getCapturePatterns().body!!
    }

    @Then("it is told the pages of {string} to send")
    fun told(source: String) {
        val own = patterns.single { it.source == source }
        assertTrue(own.patterns.isNotEmpty(), "$own")
    }

    @Then("it is told the folder of the extension and its version")
    fun extension() {
        val info = captures.getExtension().body!!
        val manifest = assertNotNull(info.manifest, "$info")
        assertTrue(Files.isRegularFile(Path.of(manifest)), manifest)
        assertTrue(info.version?.matches(Regex("[0-9]+([.][0-9]+)+")) == true, "$info")
    }

    @Then("the page of the work {string} of {string} is the latest sent, titled {string}")
    fun latest(work: String, source: String, title: String) {
        val page = captures.recentCaptures().body!!.first()
        val id = stores.source(source)?.items?.idOf(work)
        assertEquals(listOf<Any?>(source, id, title, true), listOf(page.source, page.item, page.title, page.read))
    }

    private fun site(source: String) = stores.source(source)!!.source as SiteSource

    @Given("the reader of {string} fails on every page")
    fun failing(source: String) {
        site(source).failing = true
    }

    @When("the reader of {string} is mended")
    fun mended(source: String) {
        site(source).failing = false
    }

    /** Whatever a scenario that failed left: every site's reader mended. */
    @After fun mendedAll() = stores.sources.forEach { (it.source as? SiteSource)?.failing = false }

    @Then("the latest page sent is of the work {string} of {string}, not read")
    fun latestUnread(work: String, source: String) {
        val page = captures.recentCaptures().body!!.first()
        assertEquals(listOf(source, "https://$source.example/work/$work"), listOf(page.source, page.url))
        assertFalse(page.read, "$page")
    }

    @When("the iPad asks for its script at {string}")
    fun scriptAsked(address: String) {
        val request = MockHttpServletRequest("GET", "/userscript/recommend4me.user.js")
        request.addHeader("X-Forwarded-Proto", address.substringBefore("://"))
        request.addHeader("X-Forwarded-Host", address.substringAfter("://"))
        script = userScript.userScript(request).body
    }

    /** A client of a network let in, not the proxy, asks at [host] naming another [address] as the proxy would. */
    @When("a client at {string} asks for the script at {string} naming the address {string}")
    fun scriptAskedNaming(client: String, host: String, address: String) {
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
