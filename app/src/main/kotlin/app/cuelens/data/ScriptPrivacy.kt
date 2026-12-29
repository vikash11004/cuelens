package app.cuelens.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONObject
import org.json.JSONArray
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Keep text out of SQLite, including statement arguments. Android generates a fresh IV per field.
internal object ScriptPrivacy {
    private const val alias = "cuelens-script-fields-v1"
    private const val provider = "AndroidKeyStore"
    private const val transformation = "AES/GCM/NoPadding"
    private const val ivBytes = 12

    @Synchronized
    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(provider).apply { load(null) }
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        check(create) { "Script key unavailable" }
        val spec = KeyGenParameterSpec.Builder(
            alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, provider)
            .apply { init(spec) }.generateKey()
    }

    fun seal(row: ScriptRow): StoredScript {
        val secret = key(true)
        fun encrypt(field: String, value: String): ByteArray {
            val cipher = Cipher.getInstance(transformation)
            cipher.init(Cipher.ENCRYPT_MODE, secret)
            cipher.updateAAD("$field:${row.id}".encodeToByteArray())
            check(cipher.iv.size == ivBytes)
            return cipher.iv + cipher.doFinal(value.encodeToByteArray())
        }
        val info = row.organization
        val json = JSONObject().put("folder", info.folder).put("category", info.category)
            .put("favorite", info.favorite).put("chapters", JSONArray().apply {
                info.chapters.forEach { put(JSONArray().put(it.offset).put(it.name)) }
            })
        return StoredScript(row.id, encrypt("title", row.title), encrypt("content", row.content),
            row.modifiedAtMillis, encrypt("metadata", json.toString()), row.used, row.deleted)
    }

    fun open(row: StoredScript): ScriptRow {
        val secret = key(false)
        fun decrypt(field: String, bytes: ByteArray): String {
            val cipher = Cipher.getInstance(transformation)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, bytes, 0, ivBytes))
            cipher.updateAAD("$field:${row.id}".encodeToByteArray())
            return cipher.doFinal(bytes, ivBytes, bytes.size - ivBytes).decodeToString()
        }
        val info = row.metadata?.let {
            val json = JSONObject(decrypt("metadata", it))
            val chapters = json.getJSONArray("chapters")
            Organization(json.getString("folder"), json.getString("category"), json.getBoolean("favorite"),
                List(chapters.length()) { i ->
                    val item = chapters.getJSONArray(i)
                    Chapter(item.getInt(0), item.getString(1))
                })
        } ?: Organization()
        return ScriptRow(row.id, decrypt("title", row.title), decrypt("content", row.content),
            row.modifiedAtMillis, info, row.used, row.deleted)
    }
}

// Room runs this in a transaction. Failure leaves v1 intact for a later retry.
val protectScriptFields = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE protected_scripts (
                id TEXT NOT NULL PRIMARY KEY, title BLOB NOT NULL,
                content BLOB NOT NULL, modifiedAtMillis INTEGER NOT NULL)""",
        )
        db.query("SELECT id, title, content, modifiedAtMillis FROM scripts").use { cursor ->
            while (cursor.moveToNext()) {
                val row = ScriptPrivacy.seal(
                    ScriptRow(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3)),
                )
                db.execSQL(
                    "INSERT INTO protected_scripts VALUES (?, ?, ?, ?)",
                    arrayOf(row.id, row.title, row.content, row.modifiedAtMillis),
                )
            }
        }
        db.execSQL("DROP TABLE scripts")
        db.execSQL("ALTER TABLE protected_scripts RENAME TO scripts")
    }
}
