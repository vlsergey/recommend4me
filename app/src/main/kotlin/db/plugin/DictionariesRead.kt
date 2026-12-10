package db.plugin

import db.dictionaries.BackupBefore
import db.dictionaries.OldCharacterKeys
import io.github.vlsergey.recommend4me.plugin.DictionariesBefore
import java.nio.file.Path
import java.sql.Connection

/**
 * WHAT A MIGRATION OF A PLUGIN'S DATABASE READS ([DictionariesBefore]): of the dictionaries by their connection [c] —
 * migrated before it — the characters of the old keys ([OldCharacterKeys]), and of the data folder [data] the backups
 * the starts took before the dictionaries' migrations ([BackupBefore]).
 */
internal class DictionariesRead(private val c: Connection, private val data: Path) : DictionariesBefore {
    private val keys by lazy { OldCharacterKeys(c) }

    override fun characterOfOldKey(key: String): Long? = keys.characterOfOldKey(key)

    override fun <T> backedUpBefore(version: String, name: String, read: (Connection) -> T): T? =
        BackupBefore.ranAt(c, version)?.let { ran -> BackupBefore(data, ran).read(name, read) }
}
