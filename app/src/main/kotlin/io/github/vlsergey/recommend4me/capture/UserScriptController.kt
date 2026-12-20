package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import jakarta.servlet.http.HttpServletRequest
import java.net.InetAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.json.JsonMapper

/**
 * What the script says it does — metadata of the script, not words of the interface; %s — the application's address.
 */
private const val DESCRIPTION =
    "Sends the open pages of books and games to the recommend4me application (%s) and shows the prediction, the grade, the tags and the hints on them"

/**
 * THE USERSCRIPT FOR SAFARI ON THE IPAD — the browser tracking and the site as the application's interface where an
 * extension of the browser cannot be installed without the App Store: a file the Userscripts app runs on the pages of
 * the sources. It is put together of the extension's own scripts (watch.js, page.js with its parts, page.css and
 * userscript.js in place of the background script), so the two never part.
 *
 * The script calls the application at the address it was asked for at: the iPad's address of it — through `tailscale
 * serve`, the name and the https of the proxy (X-Forwarded-Host and -Proto). Not a part of the JSON API: a script,
 * served as the pages of the interface are.
 */
@RestController
class UserScriptController(
    private val stores: Stores,
    private val json: JsonMapper,
    @Value("\${recommend4me.extension-dir:}") private val extensionDir: String,
) {

    // Not "produces": a refusal is answered as a problem, in JSON
    @GetMapping("/userscript/recommend4me.user.js")
    fun userScript(request: HttpServletRequest): ResponseEntity<String> {
        val folder =
            extensionDir
                .takeIf { it.isNotBlank() }
                ?.let { Path.of(it).toAbsolutePath().normalize() }
                ?.takeIf { Files.isRegularFile(it.resolve("page.js")) }
                ?: throw Refusal.NO_EXTENSION_FOLDER.refuse(
                    HttpStatus.NOT_FOUND,
                    "There is no extension folder (recommend4me.extension-dir): '$extensionDir'",
                )
        // Every page of the hosts of the sources: the script asks the application which it wants
        val hosts =
            stores.sources
                .mapNotNull { s -> runCatching { URI(s.source.homepage).host?.removePrefix("www.") }.getOrNull() }
                .distinct()
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store")
            .contentType(SCRIPT)
            .body(assemble(folder, serverOf(request), hosts, json))
    }

    /**
     * The address the script was asked for at: the proxy's name and scheme when there is one. The proxy's headers are
     * believed only of a request of this machine — `tailscale serve` connects from its loopback —: a client of the
     * networks let in sends them as well, and would choose the address the script it is given calls (#125).
     */
    private fun serverOf(request: HttpServletRequest): String {
        fun forwarded(name: String) =
            request.getHeader(name)?.substringBefore(',')?.trim()?.takeIf {
                it.isNotEmpty() && fromProxy(request)
            }
        val proto = forwarded("X-Forwarded-Proto") ?: request.scheme
        val host =
            forwarded("X-Forwarded-Host") ?: request.getHeader("Host") ?: "${request.serverName}:${request.serverPort}"
        return "$proto://$host"
    }

    /** Whether the [request] came of this machine, where the proxy runs: its address a loopback one, not looked up. */
    private fun fromProxy(request: HttpServletRequest) = runCatching {
        InetAddress.ofLiteral(request.remoteAddr).isLoopbackAddress
    }
        .getOrDefault(false)

    companion object {
        private val SCRIPT = MediaType.parseMediaType("application/javascript;charset=utf-8")

        /**
         * The parts of the site as the application's interface, in the order the extension's background script gives
         * them to a page (its PAGE_SCRIPTS, after i18n.js): each takes what those before it give, page.js — which
         * starts it — last.
         */
        val PAGE_PARTS =
            listOf(
                "page-application.js",
                "page-view.js",
                "page-fold.js",
                "page-changes.js",
                "page-values.js",
                "page-character-marks.js",
                "page-candidates.js",
                "page-scale.js",
                "page-add-field.js",
                "page-site-words.js",
                "page-tags-by-text.js",
                "page-tag-groups.js",
                "page-facets.js",
                "page-panel.js",
                "page-marks.js",
                "page-cards.js",
                "page-paging.js",
                "page-counts.js",
                "page.js",
            )

        /** The script of the extension's [folder] calling the application at [server], run on the pages of [hosts]. */
        fun assemble(folder: Path, server: String, hosts: List<String>, json: JsonMapper): String {
            fun read(name: String) = Files.readString(folder.resolve(name))
            val version =
                runCatching { json.readTree(folder.resolve("manifest.json").toFile()).get("version")?.asString() }
                    .getOrNull() ?: "0"
            return buildString {
                appendLine("// ==UserScript==")
                appendLine("// @name         recommend4me")
                appendLine("// @namespace    https://github.com/vlsergey/recommend4me")
                appendLine("// @version      $version")
                appendLine("// @description  " + DESCRIPTION.format(server))
                hosts.forEach { host ->
                    appendLine("// @match        *://$host/*")
                    appendLine("// @match        *://*.$host/*")
                }
                appendLine("// @grant        GM.xmlHttpRequest")
                appendLine("// @run-at       document-end")
                appendLine("// @noframes")
                appendLine("// @downloadURL  $server/userscript/recommend4me.user.js")
                appendLine("// @updateURL    $server/userscript/recommend4me.user.js")
                appendLine("// ==/UserScript==")
                appendLine("(() => {")
                appendLine("const R4M_SERVER = ${json.writeValueAsString(server)};")
                appendLine("const R4M_CSS = ${json.writeValueAsString(read("page.css"))};")
                // The extension's words and t(): the parts of page.js call them
                appendLine(read("i18n.js"))
                appendLine(read("i18n-tags.js"))
                appendLine("function runPage() {")
                PAGE_PARTS.forEach { appendLine(read(it)) }
                appendLine("}")
                appendLine(read("watch.js"))
                appendLine(read("userscript.js"))
                appendLine("})();")
            }
        }
    }
}
