package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_DIGEST
import io.github.vlsergey.recommend4me.database.agents.tables.references.WORK_STATEMENT
import io.github.vlsergey.recommend4me.database.oneOf
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** Evidence can start with either a portion summary or a statement. Each normalized work occurs once. */
class NotedWork(val work: Long, val statements: Int, val digests: Int)

class NotedWorks(private val db: DSLContext) {
    /** Read just the keys after the cursor from each index. Count notes only for keys on this page. */
    fun page(after: Long, limit: Int): List<NotedWork> {
        val s = WORK_STATEMENT
        val d = WORK_DIGEST
        val summaries = db.selectDistinct(d.WORK).from(d).where(d.WORK.gt(after)).orderBy(d.WORK).limit(limit)
        val keys =
            db.selectDistinct(s.WORK)
                .from(s)
                .where(s.WORK.gt(after))
                .orderBy(s.WORK)
                .limit(limit)
                .union(summaries)
                .orderBy(1)
                .limit(limit)
                .fetch { it.value1()!! }
        if (keys.isEmpty()) return emptyList()
        val statements =
            db.select(s.WORK, DSL.count())
                .from(s)
                .where(s.WORK.oneOf(keys))
                .groupBy(s.WORK)
                .fetch { it.value1()!! to it.value2()!! }
                .toMap()
        val digests =
            db.select(d.WORK, DSL.count())
                .from(d)
                .where(d.WORK.oneOf(keys))
                .groupBy(d.WORK)
                .fetch { it.value1()!! to it.value2()!! }
                .toMap()
        return keys.map { NotedWork(it, statements[it] ?: 0, digests[it] ?: 0) }
    }
}
