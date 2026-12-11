package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_CHOICE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_CLASS
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER_PROPERTY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CLASS
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CLASS_CHOICE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_PROPERTY
import io.github.vlsergey.recommend4me.database.oneOf
import org.jooq.DSLContext

/**
 * THE ROWS OF AN ENTRY OF A CATALOGUE IN THE DICTIONARY, AS IT GOES ([EntryRemoval]): its statements, its characters
 * with theirs and their classes, the user's words on which of its classes and characters are kept — deleted by its key,
 * what refers to a row before it — and the classes no character of another entry is of any more.
 */
internal object EntryRows {

    /** How many words the user said of which of the classes and the characters of the entry [key] are kept. */
    fun choicesOf(db: DSLContext, key: UniverseKey): Int =
        db.fetchCount(
            UNIVERSE_CLASS_CHOICE,
            UNIVERSE_CLASS_CHOICE.CATALOGUE.eq(key.catalogue),
            UNIVERSE_CLASS_CHOICE.UNIVERSE_ID.eq(key.id),
        ) +
            db.fetchCount(
                UNIVERSE_CHARACTER_CHOICE,
                UNIVERSE_CHARACTER_CHOICE.CATALOGUE.eq(key.catalogue),
                UNIVERSE_CHARACTER_CHOICE.UNIVERSE_ID.eq(key.id),
            )

    /** The entry [key] gone with its rows, and the classes it alone used. */
    fun drop(t: DSLContext, key: UniverseKey) {
        val classes =
            t.selectDistinct(UNIVERSE_CHARACTER_CLASS.CLASS_ID)
                .from(UNIVERSE_CHARACTER_CLASS)
                .where(
                    UNIVERSE_CHARACTER_CLASS.CATALOGUE.eq(key.catalogue),
                    UNIVERSE_CHARACTER_CLASS.UNIVERSE_ID.eq(key.id),
                )
                .fetchSet { it.value1()!! }
        val c = key.catalogue
        val u = key.id
        val p = UNIVERSE_CHARACTER_PROPERTY
        t.deleteFrom(p).where(p.CATALOGUE.eq(c), p.UNIVERSE_ID.eq(u)).execute()
        val k = UNIVERSE_CHARACTER_CLASS
        t.deleteFrom(k).where(k.CATALOGUE.eq(c), k.UNIVERSE_ID.eq(u)).execute()
        val ch = UNIVERSE_CHARACTER
        t.deleteFrom(ch).where(ch.CATALOGUE.eq(c), ch.UNIVERSE_ID.eq(u)).execute()
        val cc = UNIVERSE_CHARACTER_CHOICE
        t.deleteFrom(cc).where(cc.CATALOGUE.eq(c), cc.UNIVERSE_ID.eq(u)).execute()
        val kc = UNIVERSE_CLASS_CHOICE
        t.deleteFrom(kc).where(kc.CATALOGUE.eq(c), kc.UNIVERSE_ID.eq(u)).execute()
        val up = UNIVERSE_PROPERTY
        t.deleteFrom(up).where(up.CATALOGUE.eq(c), up.UNIVERSE_ID.eq(u)).execute()
        t.deleteFrom(UNIVERSE).where(UNIVERSE.CATALOGUE.eq(c), UNIVERSE.UNIVERSE_ID.eq(u)).execute()
        dropUnused(t, c, classes)
    }

    /** Of the [classes] of an entry gone, those no character of another entry is of and no word of the user names. */
    private fun dropUnused(t: DSLContext, catalogue: String, classes: Set<String>) {
        if (classes.isEmpty()) return
        val k = UNIVERSE_CHARACTER_CLASS
        val kc = UNIVERSE_CLASS_CHOICE
        val used =
            t.selectDistinct(k.CLASS_ID)
                .from(k)
                .where(k.CATALOGUE.eq(catalogue), k.CLASS_ID.oneOf(classes))
                .fetchSet(k.CLASS_ID) +
                t.selectDistinct(kc.CLASS_ID)
                    .from(kc)
                    .where(kc.CATALOGUE.eq(catalogue), kc.CLASS_ID.oneOf(classes))
                    .fetchSet(kc.CLASS_ID)
        t.deleteFrom(UNIVERSE_CLASS)
            .where(
                UNIVERSE_CLASS.CATALOGUE.eq(catalogue),
                UNIVERSE_CLASS.CLASS_ID.oneOf(classes.filter { it !in used }),
            )
            .execute()
    }
}
