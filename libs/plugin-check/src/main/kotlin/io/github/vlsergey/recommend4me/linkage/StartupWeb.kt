package io.github.vlsergey.recommend4me.linkage

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import tools.jackson.databind.json.JsonMapper

/** The launcher owns the HTTP addresses until the application's connectors are ready to start. */
class StartupWeb(
    private val allowed: (String) -> Boolean,
    private val ours: (String) -> Boolean,
) : AutoCloseable {
    private val started = System.nanoTime()
    private val servers = mutableListOf<HttpServer>()
    private val page = checkNotNull(javaClass.getResourceAsStream("/startup.html")).use { it.readAllBytes() }
    @Volatile private var status = Status("plugins")
    private val mapper = JsonMapper.builder().build()

    fun listen(address: InetAddress, port: Int): Int {
        val server = HttpServer.create(InetSocketAddress(address, port), 0)
        server.createContext("/") { request -> request.use { handle(it) } }
        server.start()
        servers.add(server)
        return server.address.port
    }

    fun stage(name: String, detail: String = "") {
        status = Status(name, detail)
    }

    fun ask(problem: Incompatibility): CompletableFuture<PluginDecision> {
        val prompt = Prompt(problem)
        status = Status("warning", prompt = prompt)
        return prompt.answer.thenApply { choice ->
            stage(if (choice == PluginDecision.EXIT) "exit" else "plugins")
            choice
        }
    }

    private fun handle(request: HttpExchange) {
        val host = request.requestHeaders.getFirst("Host").orEmpty()
        request.responseHeaders.set("Cache-Control", "no-store")
        request.responseHeaders.set("X-Content-Type-Options", "nosniff")
        request.responseHeaders.set("X-Frame-Options", "DENY")
        request.responseHeaders.set("X-Recommend4me-Startup", "1")
        val path = request.requestURI.path
        when {
            !allowed(request.remoteAddress.address.hostAddress) || !ours(host) ->
                request.empty(HttpURLConnection.HTTP_FORBIDDEN)
            request.requestMethod == "POST" && path == "/_startup/decision" -> decide(request, host)
            request.requestMethod != "GET" -> request.empty(HttpURLConnection.HTTP_UNAVAILABLE)
            path == "/_startup/status" -> request.send("application/json", snapshot())
            path.startsWith("/api/") || path.startsWith("/_startup/") ->
                request.empty(HttpURLConnection.HTTP_UNAVAILABLE)
            else -> request.send("text/html", page)
        }
    }

    private fun snapshot(): ByteArray {
        val current = status
        val prompt = current.prompt
        return mapper.writeValueAsBytes(
            mapOf(
                "stage" to current.stage,
                "detail" to current.detail,
                "elapsed" to TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - started),
                "token" to prompt?.token,
                "plugin" to prompt?.problem?.plugin,
                "version" to prompt?.problem?.version,
                "reason" to prompt?.problem?.details,
            )
        )
    }

    @Synchronized
    private fun decide(request: HttpExchange, host: String) {
        val choice = PluginDecision.entries.find { it.name == request.requestURI.rawQuery }
        val prompt = status.prompt
        when {
            request.requestHeaders.getFirst("Origin") != "http://$host" ->
                request.empty(HttpURLConnection.HTTP_FORBIDDEN)
            choice == null -> request.empty(HttpURLConnection.HTTP_BAD_REQUEST)
            prompt == null ||
                prompt.answer.isDone ||
                request.requestHeaders.getFirst("X-Startup-Token") != prompt.token ->
                request.empty(HttpURLConnection.HTTP_CONFLICT)
            else -> {
                request.empty(HttpURLConnection.HTTP_NO_CONTENT)
                prompt.answer.complete(choice)
            }
        }
    }

    private fun HttpExchange.empty(code: Int) = sendResponseHeaders(code, -1)

    private fun HttpExchange.send(type: String, bytes: ByteArray) {
        responseHeaders.set("Content-Type", "$type; charset=utf-8")
        sendResponseHeaders(HttpURLConnection.HTTP_OK, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }

    @Synchronized
    override fun close() {
        servers.forEach { it.stop(0) }
        servers.clear()
        status.prompt?.answer?.complete(PluginDecision.EXIT)
    }

    private class Status(val stage: String, val detail: String = "", val prompt: Prompt? = null)

    private class Prompt(val problem: Incompatibility) {
        val token = UUID.randomUUID().toString()
        val answer = CompletableFuture<PluginDecision>()
    }
}
