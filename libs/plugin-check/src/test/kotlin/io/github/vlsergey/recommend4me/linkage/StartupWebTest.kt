package io.github.vlsergey.recommend4me.linkage

import java.net.InetAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import tools.jackson.databind.json.JsonMapper

class StartupWebTest {
    @Test
    fun startupNeedsNoSpringAndOnlyTheCurrentQuestionCanBeAnswered() {
        StartupWeb({ it == "127.0.0.1" }, { it.startsWith("127.0.0.1:") }).use { web ->
            val origin = "http://127.0.0.1:${web.listen(InetAddress.getByName("127.0.0.1"),0)}"
            HttpClient.newHttpClient().use { client ->
                fun get(path: String) =
                    client.send(
                        HttpRequest.newBuilder(URI.create(origin + path)).GET().build(),
                        HttpResponse.BodyHandlers.ofString(),
                    )
                fun decision(token: String, choice: String, from: String = origin): Int {
                    val request =
                        HttpRequest.newBuilder(URI.create("$origin/_startup/decision?$choice"))
                            .header("X-Startup-Token", token)
                            .header("Origin", from)
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build()
                    return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
                }
                val page = get("/books?filter=some")
                assertContains(page.body(), "location.reload()")
                assertEquals("no-store", page.headers().firstValue("Cache-Control").get())
                assertEquals(503, get("/api/tasks").statusCode())
                web.stage("database", "source/corrections")
                assertContains(get("/_startup/status").body(), "source/corrections")
                val answer = web.ask(Incompatibility("example", "deadbeef", "Missing method"))
                val state = JsonMapper.builder().build().readTree(get("/_startup/status").body())
                val token = state.get("token").asString()
                assertEquals("example", state.get("plugin").asString())
                assertEquals(403, decision(token, "ALL", "https://other.example"))
                assertEquals(400, decision(token, "other"))
                assertEquals(409, decision("wrong", "EXIT"))
                assertFalse(answer.isDone)
                assertEquals(204, decision(token, "ONCE"))
                assertEquals(PluginDecision.ONCE, answer.join())
                val second = web.ask(Incompatibility("another", "abcdef", "Missing type"))
                assertEquals(409, decision(token, "EXIT"))
                assertFalse(second.isDone)
                web.close()
                assertEquals(PluginDecision.EXIT, second.join())
            }
        }
    }
}
