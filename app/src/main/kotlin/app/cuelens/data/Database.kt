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

data class ScriptRow(
    val id: String,
    val title: String,
    val content: String,
    val modifiedAtMillis: Long,
) {
    override fun toString() = "ScriptRow(redacted)"
}

@Entity(tableName = "scripts")
class StoredScript(
    @PrimaryKey val id: String,
    val title: ByteArray,
    val content: ByteArray,
    val modifiedAtMillis: Long,
)

@Dao
abstract class ScriptDao {
    @Query("SELECT COUNT(*) FROM scripts")
    abstract fun observeCount(): Flow<Int>

    @Query("SELECT id FROM scripts ORDER BY modifiedAtMillis DESC")
    abstract suspend fun ids(): List<String>

    @Query("DELETE FROM scripts WHERE id = :id")
    abstract suspend fun delete(id: String)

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

@Database(entities = [StoredScript::class], version = 2, exportSchema = true)
abstract class CueDatabase : RoomDatabase() {
    abstract fun scripts(): ScriptDao
}

class RoomLocalData(private val database: () -> CueDatabase) : LocalData {
    override val scriptCount = flow { emitAll(database().scripts().observeCount()) }.flowOn(Dispatchers.IO)
}
