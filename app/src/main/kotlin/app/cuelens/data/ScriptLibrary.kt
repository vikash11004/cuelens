package app.cuelens.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.UUID

internal data class Listing(val id: String, val label: String, val info: Organization,
    val modified: Long, val used: Long?, val deleted: Long?, val readable: Boolean)

internal class ScriptLibrary(private val dao: () -> ScriptDao) {
    suspend fun association(session: String) = withContext(Dispatchers.IO) { dao().association(session) }

    suspend fun forRetake(session: String) = withContext(Dispatchers.IO) {
        dao().association(session)?.let { dao().find(it.scriptId) }
            ?.takeIf { it.deleted == null && it.content.isNotBlank() }
    }
    suspend fun current(selected: String?) = withContext(Dispatchers.IO) {
        val ids = dao().ids()
        (listOfNotNull(selected) + ids).distinct().firstNotNullOfOrNull { id ->
            dao().find(id)?.takeIf { it.deleted == null }
        }
    }

    suspend fun search(query: String) = withContext(Dispatchers.IO) {
        val source = dao()
        source.ids().chunked(8).flatMap { ids ->
            ensureActive()
            source.batch(ids).mapNotNull {
                ensureActive()
                val row = ScriptPrivacy.open(it)
                val info = row.organization
                if (listOf(row.title, row.content, info.folder, info.category).none { it.contains(query, true) } &&
                    info.chapters.none { it.name.contains(query, true) }) return@mapNotNull null
                Listing(row.id, row.title.ifBlank { row.content.trimStart().take(48) }, info,
                    row.modifiedAtMillis, row.used, row.deleted, row.content.isNotBlank())
            }
        }
    }

    suspend fun save(row: ScriptRow) = withContext(Dispatchers.IO) { dao().save(row) }

    suspend fun open(id: String) = withContext(Dispatchers.IO) {
        val row = checkNotNull(dao().find(id)).copy(used = System.currentTimeMillis(), deleted = null)
        dao().save(row)
        row
    }

    suspend fun create(title: String, body: String, info: Organization = Organization()): ScriptRow {
        val now = System.currentTimeMillis()
        return ScriptRow(UUID.randomUUID().toString(), title, body, now, info, now).also { save(it) }
    }

    suspend fun purge(id: String) = withContext(Dispatchers.IO) {
        check(dao().find(id)?.deleted != null)
        dao().delete(id)
    }
}
