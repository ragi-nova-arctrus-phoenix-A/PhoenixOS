package app.socialos.media

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Bounded, on-device document extraction. Source files are supplied from the
 * temporary media pipeline and must never be retained by this analyser.
 */
object LocalDocumentTextExtractor {
    private const val MAX_TEXT_BYTES = 1L * 1024L * 1024L
    private const val MAX_DOCX_XML_BYTES = 2L * 1024L * 1024L
    private const val MAX_DOCX_EXPANDED_BYTES = 12L * 1024L * 1024L
    private const val MAX_DOCX_ENTRIES = 200
    private const val MAX_PDF_PAGES = 8
    private const val MAX_PAGE_PIXELS = 1_000_000L
    private const val MAX_EXTRACTED_CHARS = 6_000
    private const val ANALYZER_ID = "phoenix-local-document-extraction-v1"

    fun supportsDocument(mimeType: String, fileName: String?): Boolean {
        val mime = mimeType.substringBefore(';').trim().lowercase()
        val extension = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return extension in setOf("pdf", "docx", "txt", "csv", "md", "json") ||
            mime == "application/pdf" ||
            mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
            mime in setOf("text/plain", "text/csv", "text/markdown", "application/json")
    }

    fun analyse(file: File, mimeType: String, fileName: String?): LocalMediaAnalysis {
        require(file.isFile && file.length() in 1L..TemporaryMediaProcessor.DEFAULT_MAX_BYTES) {
            "Document is missing or exceeds the local analysis size limit."
        }
        val extension = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val mime = mimeType.substringBefore(';').trim().lowercase()
        val extracted = when {
            extension == "pdf" || mime == "application/pdf" -> extractPdf(file)
            extension == "docx" || mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
                extractDocx(file)
            extension in setOf("txt", "csv", "md", "json") ||
                mime in setOf("text/plain", "text/csv", "text/markdown", "application/json") -> extractPlainText(file)
            else -> error("This document format is not supported by the local text extractor.")
        }
        val text = sanitise(extracted.text).take(MAX_EXTRACTED_CHARS)
        val note = when {
            text.isBlank() -> "No readable text was extracted."
            extracted.truncated -> "Text excerpt is limited by the local extraction cap."
            else -> "Text extracted locally."
        }
        return LocalMediaAnalysis(
            category = "document_text",
            description = "${extracted.label}: $note",
            analyzerId = ANALYZER_ID
        ).copyDescriptionWithText(text)
    }

    private data class Extracted(val label: String, val text: String, val truncated: Boolean)

    private fun extractPlainText(file: File): Extracted {
        require(file.length() <= MAX_TEXT_BYTES) { "Text document exceeds the 1 MB extraction limit." }
        val bytes = FileInputStream(file).use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_TEXT_BYTES) { "Text document exceeds the 1 MB extraction limit." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        return Extracted("Text document", bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"), false)
    }

    private fun extractDocx(file: File): Extracted {
        val xml = ByteArrayOutputStream()
        var entries = 0
        var expanded = 0L
        var foundDocument = false
        ZipInputStream(FileInputStream(file)).use { zip ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                require(entries <= MAX_DOCX_ENTRIES) { "DOCX contains too many ZIP entries." }
                require(!entry.name.startsWith("/") && !entry.name.split('/').contains("..")) {
                    "DOCX contains an unsafe ZIP path."
                }
                val isDocumentXml = entry.name == "word/document.xml"
                if (isDocumentXml) {
                    require(!foundDocument) { "DOCX contains duplicate document XML entries." }
                    foundDocument = true
                }
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    expanded += count
                    require(expanded <= MAX_DOCX_EXPANDED_BYTES) {
                        "DOCX expanded content exceeds the 12 MB safety limit."
                    }
                    if (isDocumentXml) {
                        require(xml.size().toLong() + count <= MAX_DOCX_XML_BYTES) {
                            "DOCX document text exceeds the 2 MB extraction limit."
                        }
                        xml.write(buffer, 0, count)
                    }
                }
                zip.closeEntry()
            }
        }
        require(foundDocument) { "DOCX does not contain a readable document body." }
        val xmlText = xml.toString("UTF-8")
        return Extracted("DOCX document", extractDocxXmlText(xmlText), false)
    }

    /** Extracts Word text runs without resolving external entities or loading external resources. */
    fun extractDocxXmlText(xml: String): String {
        require(xml.length <= MAX_DOCX_XML_BYTES) { "DOCX document XML exceeds the extraction limit." }
        val runs = Regex("<w:t(?:\\s+[^>]*)?>(.*?)</w:t>", setOf(RegexOption.DOT_MATCHES_ALL))
            .findAll(xml)
            .map { decodeXmlText(it.groupValues[1]) }
            .filter { it.isNotBlank() }
            .toList()
        return runs.joinToString(" ").take(MAX_EXTRACTED_CHARS)
    }

    private fun decodeXmlText(value: String): String {
        val named = value.replace("&amp;", "&").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&quot;", "\\"").replace("&apos;", "'")
        return Regex("&#(x[0-9a-fA-F]+|[0-9]+);").replace(named) { match ->
            val token = match.groupValues[1]
            val codePoint = if (token.startsWith("x", true)) token.drop(1).toIntOrNull(16) else token.toIntOrNull()
            if (codePoint != null && Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else ""
        }
    }

    private fun extractPdf(file: File): Extracted {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                require(renderer.pageCount > 0) { "PDF has no readable pages." }
                val pageCount = minOf(renderer.pageCount, MAX_PDF_PAGES)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val pages = StringBuilder()
                try {
                    for (index in 0 until pageCount) {
                        val page = renderer.openPage(index)
                        try {
                            val scale = minOf(1.0, sqrt(MAX_PAGE_PIXELS.toDouble() / (page.width.toLong() * page.height.toLong())))
                            val width = max(1, (page.width * scale).toInt())
                            val height = max(1, (page.height * scale).toInt())
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).text
                                if (text.isNotBlank()) pages.append(text).append('\n')
                            } finally {
                                bitmap.recycle()
                            }
                        } finally {
                            page.close()
                        }
                    }
                } finally {
                    recognizer.close()
                }
                return Extracted(
                    "PDF (${pageCount} of ${renderer.pageCount} pages scanned)",
                    pages.toString(),
                    renderer.pageCount > MAX_PDF_PAGES
                )
            }
        }
    }

    private fun sanitise(value: String): String = value
        .replace("\u0000", "")
        .filter { it == '\n' || it == '\r' || it == '\t' || !it.isISOControl() }
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()

    private fun LocalMediaAnalysis.copyDescriptionWithText(text: String): LocalMediaAnalysis =
        copy(description = if (text.isBlank()) description else "$description Extracted excerpt is available in the local transcript field.")
}
