package io.github.vlsergey.recommend4me.scenario.capture

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CapturePatterns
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
        assertEquals(listOf<Any?>(source, id, title), listOf(page.source, page.item, page.title))
    }

    @When("the iPad asks for its script at {string}")
    fun scriptAsked(address: String) {
        val request = MockHttpServletRequest("GET", "/userscript/recommend4me.user.js")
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
