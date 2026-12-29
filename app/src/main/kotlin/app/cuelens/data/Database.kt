package app.cuelens.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import app.cuelens.domain.LocalData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

data class Chapter(val offset: Int, val name: String)
data class Organization(
    val folder: String = "", val category: String = "", val favorite: Boolean = false,
    val chapters: List<Chapter> = emptyList(),
) {
    fun rebase(before: String, after: String): Organization {
        if (before == after || chapters.isEmpty()) return this
        val start = before.commonPrefixWith(after).length
        val suffix = before.substring(start).commonSuffixWith(after.substring(start)).length
        return copy(chapters = chapters.map {
            val offset = when {
                it.offset == 0 || it.offset < start -> it.offset
                it.offset >= before.length - suffix -> it.offset + after.length - before.length
                else -> start
            }
            it.copy(offset = offset)
        })
    }
}

data class ScriptRow(
    val id: String,
    val title: String,
    val content: String,
    val modifiedAtMillis: Long,
    val organization: Organization = Organization(),
    val used: Long? = null,
    val deleted: Long? = null,
) {
    override fun toString() = "ScriptRow(redacted)"
}

@Entity(tableName = "scripts")
class StoredScript(
    @PrimaryKey val id: String,
    val title: ByteArray,
    val content: ByteArray,
    val modifiedAtMillis: Long,
    val metadata: ByteArray?,
    val used: Long?,
    val deleted: Long?,
)

@Entity(tableName = "session_scripts", foreignKeys = [androidx.room.ForeignKey(
    entity = StoredScript::class, parentColumns = ["id"], childColumns = ["scriptId"],
    onDelete = androidx.room.ForeignKey.CASCADE
)], indices = [androidx.room.Index("scriptId")])
data class SessionScript(@PrimaryKey val sessionId: String, val scriptId: String, val revision: Long)

val libraryMigration = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE scripts ADD COLUMN metadata BLOB")
        db.execSQL("ALTER TABLE scripts ADD COLUMN used INTEGER")
        db.execSQL("ALTER TABLE scripts ADD COLUMN deleted INTEGER")
        db.execSQL("""CREATE TABLE session_scripts(sessionId TEXT NOT NULL PRIMARY KEY,
            scriptId TEXT NOT NULL, revision INTEGER NOT NULL,
            FOREIGN KEY(scriptId) REFERENCES scripts(id) ON DELETE CASCADE)""")
        db.execSQL("CREATE INDEX index_session_scripts_scriptId ON session_scripts(scriptId)")
    }
}

@Dao
abstract class ScriptDao {
    @Query("SELECT COUNT(*) FROM scripts WHERE deleted IS NULL")
    abstract fun observeCount(): Flow<Int>

    @Query("SELECT id FROM scripts ORDER BY modifiedAtMillis DESC")
    abstract suspend fun ids(): List<String>

    @Query("DELETE FROM scripts WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Upsert abstract suspend fun associate(link: SessionScript)

    @Query("SELECT * FROM session_scripts WHERE sessionId = :session")
    abstract suspend fun association(session: String): SessionScript?

    @Upsert
    protected abstract suspend fun store(script: StoredScript)

    @Query("SELECT * FROM scripts WHERE id = :id")
    protected abstract suspend fun load(id: String): StoredScript?

    suspend fun save(script: ScriptRow) = withContext(Dispatchers.IO) {
        store(ScriptPrivacy.seal(script))
    }

    suspend fun find(id: String): ScriptRow? = withContext(Dispatchers.IO) {
        load(id)?.let(ScriptPrivacy::open)
    }
}

@Database(entities = [StoredScript::class, SessionScript::class], version = 3, exportSchema = true)
abstract class CueDatabase : RoomDatabase() {
    abstract fun scripts(): ScriptDao
}

class RoomLocalData(private val database: () -> CueDatabase) : LocalData {
    override val scriptCount = flow { emitAll(database().scripts().observeCount()) }.flowOn(Dispatchers.IO)
}
