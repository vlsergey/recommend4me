package io.github.vlsergey.recommend4me.database

import db.app.NamedFacetFile
import db.app.V12__named_values_left
import db.app.V22__task_rows_filled
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.Source
import org.jooq.DSLContext
import org.springframework.beans.factory.DisposableBean
import org.springframework.stereotype.Component

/**
 * THE APPLICATION'S OWN DATABASE: its settings ([io.github.vlsergey.recommend4me.settings.Settings]) and the queue of
 * its computations with their last runs ([io.github.vlsergey.recommend4me.task.QueuedTasks]). Opened before the
 * sources' files: a migration of it reads them.
 */
@Component
class AppDatabase(folder: DataFolder, sources: List<Source> = emptyList()) : DisposableBean {
    /** The file, for a query of it ([DatabaseQueries]). */
    val database =
        Database(
            "app",
            DataFolder.database(folder.root, "app"),
            "app",
            code =
                listOf(
                    // The works of the queue keying the authors whose names the items still have, of every source's
                    // facet of the authors given by their names
                    V12__named_values_left(
                        sources.flatMap { s ->
                            s.schema.facets
                                .filter { it.role == FacetRole.AUTHOR }
                                .mapNotNull { f ->
                                    f.byName?.let {
                                        NamedFacetFile(s.id, f.key, it, folder.source(s.id).resolve("source"))
                                    }
                                }
                        }
                    ),
                    // The rows of the tasks made of the queue and the runs kept before: a source's work of its type
                    V22__task_rows_filled(sources.associate { it.id to it.contentType }),
                ),
        )

    val dsl: DSLContext = database.dsl

    override fun destroy() = database.close()
}
