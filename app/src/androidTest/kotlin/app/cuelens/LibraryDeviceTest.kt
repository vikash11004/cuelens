package app.cuelens

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.data.*
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class LibraryDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun migrateV2PreserveAndOrganize() = runBlocking {
        val name = UUID.randomUUID().toString()
        val row = ScriptRow("id", "private", "body", 12)
        val old = ScriptPrivacy.seal(row)
        context.openOrCreateDatabase(name, 0, null).use {
            it.execSQL("CREATE TABLE scripts(id TEXT PRIMARY KEY NOT NULL,title BLOB NOT NULL,content BLOB NOT NULL,modifiedAtMillis INTEGER NOT NULL)")
            it.execSQL("INSERT INTO scripts VALUES (?,?,?,?)", arrayOf(old.id, old.title, old.content, old.modifiedAtMillis))
            it.version = 2
        }
        val db = Room.databaseBuilder(context, CueDatabase::class.java, name).addMigrations(libraryMigration).build()
        try {
            val dao = db.scripts()
            val library = ScriptLibrary { dao }
            assertEquals(row, library.current(null))
            val info = Organization("Science", "Field", true, listOf(Chapter(2, "Opening")))
            library.save(row.copy(organization = info))
            assertEquals(info, library.search("OPEN").single().info)
            assertTrue(library.search("other").isEmpty())
            assertEquals("id", library.search("body").single().id)
            val copy = library.create("private copy", row.content, info)
            val link = SessionScript("session", copy.id, copy.modifiedAtMillis)
            dao.associate(link)
            library.save(copy.copy(deleted = 10))
            assertEquals(1, dao.observeCount().first())
            assertEquals(row.id, library.current(copy.id)?.id)
            val restored = library.open(copy.id)
            assertNull(restored.deleted)
            assertNotNull(restored.used)
            assertEquals(link, dao.association("session"))
            library.save(restored.copy(deleted = 11))
            library.purge(copy.id)
            assertNull(dao.association("session"))
            assertNull(dao.find(copy.id))
            assertEquals(1, dao.observeCount().first())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    private fun extract(i: Int, data: ByteArray) = ScriptDocuments.extract(context, ScriptDocuments.types[i], data)

    @Test fun textAndShareValidation() {
        assertEquals("Hello\nदुनिया", extract(0, "Hello\r\nदुनिया".encodeToByteArray()))
        for (bad in listOf(byteArrayOf(0), byteArrayOf(-1), byteArrayOf(), "x".repeat(100001).encodeToByteArray())) {
            assertThrows(Exception::class.java) { extract(0, bad) }
        }
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, "shared")
        assertEquals("shared", ScriptDocuments.shared(context, intent).second)
        intent.putExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri.parse("file:///private"))
        assertThrows(Exception::class.java) { ScriptDocuments.shared(context, intent) }
    }

    @Test fun docxAndInvalidZip() {
        fun zip(xml: String) = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use {
                it.putNextEntry(ZipEntry("[Content_Types].xml"))
                it.write("<Types><Override ContentType='application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml'/></Types>".encodeToByteArray())
                it.putNextEntry(ZipEntry("word/document.xml"))
                it.write(xml.encodeToByteArray())
            }
        }.toByteArray()
        val xml = "<w:document xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'><w:body><w:p><w:r><w:t>A &amp; B</w:t></w:r></w:p></w:body></w:document>"
        assertEquals("A & B", extract(2, zip(xml)).trim())
        assertThrows(Exception::class.java) { extract(2, zip("<!DOCTYPE x>" + xml)) }
        assertThrows(Exception::class.java) { extract(2, zip(xml.dropLast(5))) }
        assertThrows(Exception::class.java) { extract(2, byteArrayOf(1)) }
    }

    @Test fun nativePdfTextAndImageOnly() {
        fun pdf(text: String) = ByteArrayOutputStream().apply {
            val doc = PdfDocument()
            try {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(300, 300, 1).create())
                page.canvas.drawText(text, 20f, 50f, Paint().apply { textSize = 22f })
                doc.finishPage(page)
                doc.writeTo(this)
            } finally { doc.close() }
        }.toByteArray()
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            assertTrue(extract(1, pdf("Testing")).contains("Testing"))
            assertEquals(R.string.pdf_scan, assertThrows(DocumentError::class.java) { extract(1, pdf("")) }.messageId)
        } else assertEquals(R.string.pdf_old, assertThrows(DocumentError::class.java) { extract(1, pdf("Test")) }.messageId)
        assertThrows(Exception::class.java) { extract(1, "not PDF".encodeToByteArray()) }
    }
}
