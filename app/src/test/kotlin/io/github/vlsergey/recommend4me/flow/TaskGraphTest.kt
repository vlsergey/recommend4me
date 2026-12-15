package io.github.vlsergey.recommend4me.flow

import io.github.vlsergey.recommend4me.Application
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.source.Source
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.fail

/**
 * THE GRAPH OF THE KINDS OF THE BACKGROUND WORKS IS MADE OF THE CODE (owner, 2026-12-15: "try to build it of the
 * code"), for the page of the background works: of every kind ([TaskKind]) the kinds it may lead to — the works it
 * plans, and those the events it tells plan, through any events between ([EventFlow]) —, every arrow drawn, one a
 * longer way gives too among them. Written to frontend/src/task/task-graph.json, which the page draws: a change of the
 * flow and a file not changed with it fail here, the file written anew — commit it. The graph has no round: a kind
 * leading back to itself fails.
 *
 * The procedure of making it: `gradlew :app:test --tests "*TaskGraphTest*"`, then commit the file.
 */
class TaskGraphTest {
    private val file = Path.of("../frontend/src/task/task-graph.json").toAbsolutePath().normalize()

    @Test
    fun `the graph of the kinds of the works is written as the code makes it`() {
        fun of(c: Class<*>) = Path.of(c.protectionDomain.codeSource.location.toURI())
        val flow = EventFlow(CodeRead.of(of(Application::class.java), of(Source::class.java)))
        val kinds = TaskKind.entries.map { it.value }.toSortedSet()
        val leads = TaskGraph.leads(flow.edges)
        val unknown = (leads.keys + leads.values.flatten()).filter { it.label !in kinds }
        if (unknown.isNotEmpty()) fail("Works of the flow no TaskKind names: ${unknown.map { it.label }}")
        val rounds = Cycles.of(leads)
        if (rounds.isNotEmpty())
            fail(
                "Kinds of works leading back to themselves: ${rounds.map { r -> r.joinToString(" -> ") { it.label } }}"
            )
        val expected = TaskGraph.json(kinds, leads)
        val written = if (Files.exists(file)) Files.readString(file).replace("\r\n", "\n") else null
        if (written != expected) {
            Files.writeString(file, expected)
            fail("frontend/src/task/task-graph.json differed from the graph the code makes: written anew, commit it")
        }
    }
}

/** The graph of the kinds of the works, of the flow of the events and the works. */
internal object TaskGraph {
    /** Of every work, the works it leads to: directly, or through events alone. */
    fun leads(edges: Map<Node, Set<Node>>): Map<Node, Set<Node>> =
        edges.keys
            .filterIsInstance<Node.Task>()
            .associateWith { task ->
                val out = HashSet<Node>()
                val seen = HashSet<Node>()
                val next = ArrayDeque(edges[task].orEmpty())
                while (next.isNotEmpty()) {
                    val n = next.removeFirst()
                    if (!seen.add(n)) continue
                    when (n) {
                        is Node.Task -> out += n
                        is Node.Event -> next += edges[n].orEmpty()
                        else -> Unit
                    }
                }
                out - task
            }
            .filterValues { it.isNotEmpty() }

    /** The file of the page: every kind, and of those leading to others, what they lead to; sorted, one per line. */
    fun json(kinds: Set<String>, leads: Map<Node, Set<Node>>): String {
        fun quoted(s: String) = "\"$s\""
        val arrows =
            leads.entries
                .map { (from, to) -> from.label to to.map { it.label }.sorted() }
                .sortedBy { it.first }
                .joinToString(",\n") { (from, to) -> "    ${quoted(from)}: [${to.joinToString(", ") { quoted(it) }}]" }
        return buildString {
            append("{\n")
            append("  \"made\": \"of the compiled code by TaskGraphTest: written anew as the flow changes\",\n")
            append("  \"kinds\": [\n")
            append(kinds.joinToString(",\n") { "    ${quoted(it)}" })
            append("\n  ],\n")
            append("  \"leadsTo\": {\n")
            append(arrows)
            append("\n  }\n}\n")
        }
    }
}
