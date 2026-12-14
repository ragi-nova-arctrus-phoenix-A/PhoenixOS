package app.socialos.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalDocumentTextExtractorTest {
    @Test
    fun recognisesOnlySupportedDocumentTypes() {
        assertTrue(LocalDocumentTextExtractor.supportsDocument("application/pdf", "report.pdf"))
        assertTrue(LocalDocumentTextExtractor.supportsDocument("application/octet-stream", "report.docx"))
        assertTrue(LocalDocumentTextExtractor.supportsDocument("text/plain", "notes.txt"))
        assertFalse(LocalDocumentTextExtractor.supportsDocument("application/msword", "legacy.doc"))
        assertFalse(LocalDocumentTextExtractor.supportsDocument("application/octet-stream", "movie.mp4"))
    }

    @Test
    fun extractsWordTextRunsAndDecodesEntities() {
        val xml = """<w:document><w:p><w:r><w:t>Hello &amp; welcome</w:t></w:r><w:r><w:t> &#x1F525; </w:t></w:r></w:p></w:document>"""
        assertEquals("Hello & welcome 🔥", LocalDocumentTextExtractor.extractDocxXmlText(xml))
    }

    @Test
    fun extractsDocxBodyFromBoundedZipWithoutUnpackingFiles() {
        val dir = Files.createTempDirectory("phoenix-docx-test").toFile()
        val file = File(dir, "sample.docx")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write("""<w:document><w:p><w:r><w:t>Local document text</w:t></w:r></w:p></w:document>""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("word/styles.xml"))
                zip.write("<styles/>".toByteArray())
                zip.closeEntry()
            }
            val result = LocalDocumentTextExtractor.analyse(
                file,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "sample.docx"
            )
            assertEquals("document_text", result.category)
            assertEquals("Local document text", result.transcript)
            assertTrue(file.length() > 0)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsOversizedXmlBeforeParsing() {
        val oversized = "<w:t>" + "x".repeat(2 * 1024 * 1024 + 1) + "</w:t>"
        val failure = runCatching { LocalDocumentTextExtractor.extractDocxXmlText(oversized) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }
}
