package app.cuelens.data

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import app.cuelens.R
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

internal class DocumentError(val messageId: Int) : Exception()

internal object ScriptDocuments {
    private const val TXT = "text/plain"
    private const val PDF = "application/pdf"
    private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    val types = arrayOf(TXT, PDF, DOCX)
    private const val MAX = 8 * 1024 * 1024

    internal fun plainText(bytes: ByteArray): String {
        val bom = if (bytes.size < 2) 0 else java.nio.ByteBuffer.wrap(bytes).short.toInt() and 65535
        val charset = if (bom == 0xfeff || bom == 0xfffe) Charsets.UTF_16 else Charsets.UTF_8
        return charset.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    }

    private fun limited(input: InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n == -1) return out.toByteArray()
            if (n <= 0 || n > max - out.size()) throw DocumentError(R.string.import_limit)
            out.write(buffer, 0, n)
        }
    }

    fun validate(text: String): String {
        if (text.length > 100_000) throw DocumentError(R.string.import_limit)
        require(text.isNotBlank() && text.none { it.isISOControl() && it !in "\r\n\t" })
        return text.replace("\r\n", "\n").replace('\r','\n')
    }

    @Suppress("DEPRECATION")
    fun shared(context: Context, intent: Intent): Pair<String, String> {
        require(intent.action == Intent.ACTION_SEND && intent.type in types)
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        if (uri != null) {
            require(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            return read(context, uri)
        }
        require(intent.type == TXT)
        return "" to validate(requireNotNull(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)).toString())
    }

    fun read(context: Context, uri: Uri): Pair<String, String> {
        require(uri.scheme == "content")
        val resolver = context.contentResolver
        var name = ""
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                val size = it.getColumnIndex(OpenableColumns.SIZE)
                if (size >= 0 && it.getLong(size) > MAX) throw DocumentError(R.string.import_limit)
                val column = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0) name = it.getString(column).orEmpty().substringAfterLast('/')
            }
        }
        val type = resolver.getType(uri)?.substringBefore(';')
        val extension = name.substringAfterLast('.', "").lowercase()
        val expected = mapOf("txt" to TXT, "pdf" to PDF, "docx" to DOCX)[extension]
        val actual = if (type == null || type == "application/octet-stream") expected else type
        require(actual in types && (extension.isEmpty() || expected == actual))
        val bytes = checkNotNull(resolver.openInputStream(uri)).use { limited(it, MAX) }
        return name.substringBeforeLast('.').take(160) to extract(context, actual!!, bytes)
    }

    fun supportsPdf() = Build.VERSION.SDK_INT >= 35 || (Build.VERSION.SDK_INT >= 31 &&
        android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13)

    private fun pages(count: Int, text: (Int) -> List<String>) = buildString {
        if (count > 150) throw DocumentError(R.string.import_limit)
        repeat(count) { index ->
            for (block in text(index)) {
                if (block.length >= 100_000 - length) throw DocumentError(R.string.import_limit)
                appendLine(block)
            }
        }
        if (isBlank()) throw DocumentError(R.string.pdf_scan)
    }

    // Isolate extension-only classes from the verifier on Android 10 and 11.
    private object ExtendedPdf {
        @androidx.annotation.RequiresExtension(extension = Build.VERSION_CODES.S, version = 13)
        fun read(file: ParcelFileDescriptor) = android.graphics.pdf.PdfRendererPreV(file).use { pdf ->
            pages(pdf.pageCount) { i -> pdf.openPage(i).use { page -> page.textContents.map { it.text } } }
        }
    }

    fun extract(context: Context, type: String, bytes: ByteArray): String {
        require(bytes.size in 1..MAX)
        return validate(when (type) {
            TXT -> plainText(bytes).also {
                require(!it.startsWith("%PDF-"))
            }
            DOCX -> docx(bytes)
            PDF -> {
                require(bytes.size > 8 && bytes.decodeToString(0, 5) == "%PDF-")
                if (!supportsPdf()) throw DocumentError(R.string.pdf_old)
                val temp = File.createTempFile("pages", ".pdf", context.cacheDir)
                try {
                    temp.writeBytes(bytes)
                    ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                        if (Build.VERSION.SDK_INT >= 35) PdfRenderer(descriptor).use { pdf ->
                            pages(pdf.pageCount) { i -> pdf.openPage(i).use { page -> page.textContents.map { it.text } } }
                        } else if (Build.VERSION.SDK_INT >= 31 &&
                            android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13) ExtendedPdf.read(descriptor)
                        else throw DocumentError(R.string.pdf_old)
                    }
                } finally {
                    check(temp.delete())
                }
            }
            else -> error("Unsupported document")
        })
    }

    private fun docx(bytes: ByteArray): String {
        var main: ByteArray? = null
        var manifest = false
        var remaining = 16 * 1024 * 1024
        ZipInputStream(bytes.inputStream()).use { zip ->
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                require(++count <= 512)
                val part = limited(zip, remaining)
                remaining -= part.size
                when (entry.name) {
                    "[Content_Types].xml" -> manifest = part.decodeToString().contains(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml")
                    "word/document.xml" -> { require(main == null); main = part }
                }
            }
        }
        require(manifest)
        val xml = requireNotNull(main).decodeToString(throwOnInvalidSequence = true)
        require(!xml.contains("<!DOCTYPE", true) && !xml.contains("<!ENTITY", true))
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        p.setInput(xml.reader())
        val ns = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        return buildString {
            var body = false
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                require(p.depth <= 128)
                if (p.namespace != ns) continue
                if (p.eventType == XmlPullParser.START_TAG) {
                    if (p.depth == 1) require(p.name == "document")
                    if (p.name == "body" && p.depth == 2) body = true
                    if (body) when (p.name) {
                        "t" -> append(p.nextText())
                        "tab" -> append('\t')
                        "br", "cr" -> appendLine()
                    }
                } else if (p.eventType == XmlPullParser.END_TAG) {
                    if (p.name == "p" && body) appendLine()
                    if (p.name == "body") body = false
                }
                if (length > 100_000) throw DocumentError(R.string.import_limit)
            }
        }
    }
}
