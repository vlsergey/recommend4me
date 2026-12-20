package io.github.vlsergey.recommend4me.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.github.vlsergey.recommend4me.launcher.openingDatabase
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.util.concurrent.TimeUnit
import javax.sql.DataSource
import org.flywaydb.core.Flyway
import org.flywaydb.core.api.MigrationVersion
import org.flywaydb.core.api.migration.JavaMigration
import org.h2.engine.SessionLocal
import org.h2.jdbc.JdbcConnection
import org.h2.mvstore.MVStore
import org.h2.mvstore.MVStoreTool
import org.h2.mvstore.RandomAccessStore
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(Database::class.java)

/** Bytes to megabytes, as a shift: 2^20 bytes in a megabyte. */
internal const val MEGABYTE_SHIFT = 20

/**
 * One H2 file — the data of one level of one source or content type — with its own pool of connections and its own
 * migrations: the application's (`classpath:db/<kind>`), and for a source database the source's own
 * ([pluginMigrations]) with a history table of their own.
 */
class Database(
    val name: String,
    /** The file without its `.mv.db`. */
    private val file: Path,
    kind: String,
    pluginMigrations: List<String> = emptyList(),
    classLoader: ClassLoader = Thread.currentThread().contextClassLoader,
    /** The values the application's migrations of the file are written with: `${source}` of a source's file. */
    private val placeholders: Map<String, String> = emptyMap(),
    /**
     * How much of the file's pages H2 keeps read, in megabytes: H2's own cache (`CACHE_SIZE`), of the pages as it reads
     * them, scan-resistant, dropped as the file is closed; null: H2's own size. Of a source's file, whose vectors every
     * pass reads whole: a second reading of fanfics.me's 416 MB of the texts' vectors 70-95 ms with a cache of a
     * gigabyte, 300 without (the user, 2026-11-07: the database's cache, not one of ours).
     */
    private val cacheMegabytes: Int? = null,
    /**
     * The application's migrations of the file written in code and given what they need — a store outside the file they
     * move data into — numbered among those of its [kind].
     */
    private val code: List<JavaMigration> = emptyList(),
    /**
     * A new file made by the schema of its kind at once ([Schema]); false: by every migration since the first, as the
     * test of the schemas makes it to compare.
     */
    bySchema: Boolean = true,
    /**
     * Opened when a connection is first asked of it, not at once: the files of the tests' application, of 35 sites
     * every scenario of which reads one or two (owner, 2026-12-12: "a lazy mode, specially for the tests").
     */
    whenAsked: Boolean = false,
    /**
     * Told once the file is opened as it was first asked of ([whenAsked]), right after: what is to be checked of it
     * then ([io.github.vlsergey.recommend4me.source.StoreOpenings]).
     */
    private val opening: () -> Unit = {},
    /** Done with the file as it is, before its migrations: what a migration drops copied elsewhere first. */
    beforeMigrations: (DSLContext) -> Unit = {},
) : AutoCloseable {

    /**
     * The pool of the file's connections, the file opened — written anew first where it is mostly unused, then
     * migrated: at once, or as a connection is first asked of it ([whenAsked]).
     */
    private val opened: Lazy<HikariDataSource> = lazy {
        rewriteIfWasted(name, file)
        newPool().also { pool ->
            beforeMigrations(DSL.using(InlineBlobs { pool }, SQLDialect.H2))
            migrated(pool, kind, pluginMigrations, classLoader, bySchema)
        }
    }

    /** The pool of the file's connections, the file opened if it was not — and, so opened, told ([opening]). */
    private val pool: HikariDataSource
        get() =
            if (opened.isInitialized()) opened.value
            else
                opened.value.also {
                    // Two threads may both have opened it: told twice, the one told keeps the first
                    opening()
                }

    /** Whether the file is open: opened at the start, or since as it was asked of. */
    val isOpen: Boolean
        get() = opened.isInitialized()

    private fun newPool() =
        HikariDataSource(
            HikariConfig().apply {
                openingDatabase(name)
                // A writer waits for a row another transaction holds up to 10 s (2 s by default). The file
                // is compressed: the texts of chapters, the pages kept, the reviews take a fraction of the
                // space. Closed, it is compacted for up to [CLOSE_COMPACT_MS]: what a long run of writes left
                // unused is given back. Its pages read for the browser's requests first ([RequestsFirst])
                jdbcUrl =
                    "jdbc:h2:file:${RequestsFirst.url(file.toAbsolutePath().toString().replace('\\', '/'))}" +
                        ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000;COMPRESS=TRUE" +
                        ";MAX_COMPACT_TIME=$CLOSE_COMPACT_MS" +
                        (cacheMegabytes?.let { ";CACHE_SIZE=${it * KILOBYTES}" } ?: "")
                username = "sa"
                password = ""
                poolName = name
                maximumPoolSize = POOL
                // AN IDLE FILE IS CLOSED: no connection is kept once none was asked for [IDLE_MS], and H2
                // closes a file of no connection — compacted, written whole. The user's answers and grades are
                // asked for now and then: most of the time their files are closed, and a computer switched off
                // the wrong way finds them so. The next request opens the file again, in a few milliseconds
                minimumIdle = 0
                idleTimeout = IDLE_MS
            }
        )

    /** Its bytes written as bytes, not as temporary LOBs ([InlineBlobs]); the file opened as it is first asked of. */
    val dsl: DSLContext = DSL.using(InlineBlobs { pool }, SQLDialect.H2)

    init {
        if (!whenAsked) opened.value
    }

    /** The file of [pool] made by its schemas, or brought by its migrations to what they make. */
    private fun migrated(
        pool: DataSource,
        kind: String,
        pluginMigrations: List<String>,
        classLoader: ClassLoader,
        bySchema: Boolean,
    ) {
        val own = listOf("classpath:db/$kind")
        val fresh = bySchema && Schema.empty(DSL.using(pool, SQLDialect.H2))
        if (!(fresh && made(pool, kind, classLoader)))
            migrate(pool, own, "flyway_schema_history", classLoader, shared = false)
        if (pluginMigrations.isNotEmpty() && !(fresh && pluginsMade(pool, pluginMigrations, classLoader)))
            migrate(pool, pluginMigrations, PLUGIN_HISTORY, classLoader, shared = true)
    }

    /**
     * The tables of the plugins of a new file made by their schemas at once — of every location `classpath:db/<name>`
     * of their migrations, `schema/<name>.sql`: what those migrations leave on the application's schema —, their
     * history begun at the last of them ([Schema.history]), with no Flyway: a migration of the data an older file kept
     * never runs on a new one (2026-11-30: f95zone's V2, of a column the application no longer has, failed every new
     * file of it). False where a plugin has no schema: its migrations run as before.
     */
    private fun pluginsMade(pool: DataSource, locations: List<String>, classLoader: ClassLoader): Boolean {
        val scripts = locations.map {
            val name = it.substringAfterLast('/')
            name to (classLoader.getResource("schema/$name.sql")?.readText() ?: return false)
        }
        val last =
            scripts
                .map { (name, script) -> Schema.versionOf(script) ?: error("schema/$name.sql names no version") }
                .maxBy { MigrationVersion.fromVersion(it) }
        Schema.run(
            pool,
            scripts.joinToString("\n") { it.second } +
                "\n" +
                Schema.history(PLUGIN_HISTORY, last, "schema of the plugins"),
        )
        log.info("{}: the plugins' tables made by their schemas, at version {}", name, last)
        return true
    }

    /**
     * A new file made by the schema of its [kind] ([Schema]) at once, its history of the migrations begun at the
     * version the schema names ([Schema.history]), with no Flyway: those to come are applied as to any file. False of a
     * kind of no schema.
     */
    private fun made(pool: DataSource, kind: String, classLoader: ClassLoader): Boolean {
        val script = Schema.of(kind, classLoader, placeholders) ?: return false
        val version = Schema.versionOf(script) ?: error("schema/$kind.sql names no version")
        Schema.run(pool, script + "\n" + Schema.history("flyway_schema_history", version, "schema/$kind.sql"))
        log.info("{}: made by its schema, at version {}", name, version)
        return true
    }

    /**
     * Applies the migrations of [locations] with their own history [table]. The source's own migrations come to a
     * schema the application's have filled already ([shared]): their history starts from an empty baseline, version 0,
     * so that their first migration is applied too.
     */
    private fun migrate(
        pool: DataSource,
        locations: List<String>,
        table: String,
        classLoader: ClassLoader,
        shared: Boolean,
    ) {
        val result = flyway(pool, locations, table, classLoader, shared).baselineVersion("0").load().migrate()
        if (result.migrationsExecuted > 0)
            log.info("{}: {} migrations of {} applied", name, result.migrationsExecuted, locations)
    }

    /** Flyway of the migrations of [locations] with their own history [table], as [migrate] tells. */
    private fun flyway(
        pool: DataSource,
        locations: List<String>,
        table: String,
        classLoader: ClassLoader,
        shared: Boolean,
    ) =
        Flyway.configure(classLoader)
            .dataSource(pool)
            .placeholders(if (shared) emptyMap() else placeholders)
            .javaMigrations(*(if (shared) emptyList() else code).toTypedArray())
            .locations(*locations.toTypedArray())
            .table(table)
            .baselineOnMigrate(shared)

    /** The file's size and the share of it used, in per cent, as H2 counts them now. */
    fun usage(): Triple<Long, Int, Int>? =
        if (!opened.isInitialized()) null
        else
            pool.connection.use { c ->
                val mv =
                    (c.unwrap(JdbcConnection::class.java).session as? SessionLocal)?.database?.store?.mvStore
                        ?: return null
                Triple(mv.fileStore.size(), mv.fillRate, mv.fileStore.chunksFillRate)
            }

    /**
     * COMPACTS THE FILE WHILE IT IS OPEN, for at most [maxMillis]: H2 writes every change at the end of its file and
     * leaves the old pages unused, and a file written all day — the model's — is never idle long enough to be closed.
     * The pages still used are moved together and the file cut short, as on its closing; writes wait meanwhile. Done
     * only where it gives back much: a file of [MIN_COMPACT_SIZE] or more, less than [FILL_TO_COMPACT] % of it used.
     * The time H2 keeps the old pages for — what a crash falls back to — is set back after it.
     *
     * Returns the size before and after; null when it was not needed. H2's own classes: its API compacts a file at its
     * closing alone.
     */
    fun compact(maxMillis: Int): Pair<Long, Long>? =
        if (!opened.isInitialized()) null
        else
            pool.connection.use { c ->
                val session = c.unwrap(JdbcConnection::class.java).session as? SessionLocal ?: return null
                val store = session.database.store ?: return null
                val mv = store.mvStore
                val before = mv.fileStore.size()
                // The file's blocks in use, and the live pages within the chunks in them: either low, much to give back
                if (before < MIN_COMPACT_SIZE || minOf(mv.fillRate, mv.fileStore.chunksFillRate) >= FILL_TO_COMPACT)
                    return null
                val retention = mv.retentionTime
                val until = System.nanoTime() + maxMillis * 1_000_000L
                try {
                    // The chunks mostly unused written anew, their pages together
                    store.compactFile(maxMillis)
                    // And the chunks after the first free space moved into it, the file cut short: H2 does it
                    // after the rewriting alone — a file of full chunks with holes between them, a file written
                    // all day, never shrinks so — and at its closing; here a part at a time, while it shrinks
                    moveChunksTogether(mv, until)
                } finally {
                    mv.retentionTime = retention
                }
                before to mv.fileStore.size()
            }

    /**
     * Moves the chunks after the first free space of [mv]'s file into it and cuts the file short, [MOVE_BYTES] at a
     * time, while the file shrinks and [until] (of [System.nanoTime]) has not come. The old pages are kept for no time
     * meanwhile; the caller sets that time back.
     */
    private fun moveChunksTogether(mv: MVStore, until: Long) {
        val fileStore = mv.fileStore
        if (fileStore !is RandomAccessStore) return
        mv.retentionTime = 0
        var size = fileStore.size()
        while (System.nanoTime() < until) {
            fileStore.compactMoveChunks(MOVE_ANY_FILL, MOVE_BYTES, mv)
            val now = fileStore.size()
            if (now >= size) break
            size = now
        }
    }

    override fun close() {
        if (opened.isInitialized()) pool.close()
    }

    companion object {
        /** The kilobytes of a megabyte: H2 is told the size of its cache in kilobytes. */
        private const val KILOBYTES = 1024

        /**
         * A FILE MOSTLY UNUSED WRITTEN ANEW before it is opened: its live pages copied into a new file that takes its
         * place (H2's own [MVStore.compact], telling the log how far it is: [TellingFileStore]) — when it is of
         * [MIN_COMPACT_SIZE] or more and less than [FILL_TO_COMPACT] % of its chunks live. Compacting an open file
         * gives back no space H2 still counts as used though its maps hold it no more: pages of the LOBs a row once had
         * above all, dead in the maps, live in the chunks' accounts, never rewritten. Of f95zone's source, 7.9 GB
         * written over two weeks, 3 GB were left, every row and LOB as before. The new file is made beside it and put
         * in its place in one move: a run stopped meanwhile leaves the old file whole, the half-made one removed by H2
         * at the next opening.
         */
        private fun rewriteIfWasted(name: String, file: Path) {
            val mvFile = file.resolveSibling(file.fileName.toString() + ".mv.db")
            if (!Files.exists(mvFile) || Files.size(mvFile) < MIN_COMPACT_SIZE) return
            MVStoreTool.compactCleanUp(mvFile.toString())
            val live =
                MVStore.Builder().fileName(mvFile.toString()).readOnly().open().use { it.fileStore.chunksFillRate }
            if (live >= FILL_TO_COMPACT) return
            val before = Files.size(mvFile)
            val started = System.currentTimeMillis()
            // Opened and shut by H2 first: a transaction a stop left unfinished is rolled back by its undo log — the
            // file written anew renumbers its maps, and an undo log left over then refers to none (2026-11-18: the
            // model of the books would not open after it)
            DriverManager.getConnection("jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}", "sa", "")
                .use { it.createStatement().use { s -> s.execute("SHUTDOWN") } }
            // Its bytes live told as they are written: the file written anew is of them, compressed as they are
            val progress = LoggedProgress(log, "$name: bytes written anew", before * live / PERCENT)
            MVStore.compact(mvFile.toString(), true, TellingFileStore(progress))
            progress.endedIfLong()
            log.info(
                "{}: written anew from {} MB to {} MB in {} s, {} % of its chunks live before",
                name,
                before shr MEGABYTE_SHIFT,
                Files.size(mvFile) shr MEGABYTE_SHIFT,
                TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis() - started),
                live,
            )
        }

        private const val POOL = 6

        /** Leave two connections per file for requests and other users of the database during a parallel read. */
        internal const val PARALLEL_READERS = POOL - 2

        /** The history of the migrations of the plugins of a source's file, apart from the application's. */
        private const val PLUGIN_HISTORY = "plugin_schema_history"

        /** How long a connection asked for by nobody is kept: then closed, and the file with the last of them. */
        private const val IDLE_MS = 60_000L

        /** How long a file is compacted at its closing. */
        private const val CLOSE_COMPACT_MS = 2_000

        /** A file smaller is not compacted while open: what it would give back is little. */
        private const val MIN_COMPACT_SIZE = 64L shl 20

        /** A file of less than this share of it used, in per cent, is compacted while open. */
        private const val FILL_TO_COMPACT = 70

        /** The chunks moved to the free space before the file is cut short, at a time: the writes wait meanwhile. */
        private const val MOVE_BYTES = 512L shl 20

        /**
         * The fill rate of the file, in per cent, up to which H2 moves its chunks together: a hundred, whatever the
         * file's — the caller has judged it worth it already.
         */
        private const val MOVE_ANY_FILL = 100

        /** A share in per cent, of a whole of a hundred. */
        private const val PERCENT = 100
    }
}
