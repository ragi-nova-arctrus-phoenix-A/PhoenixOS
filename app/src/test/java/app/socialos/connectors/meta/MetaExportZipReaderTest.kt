package app.socialos.connectors.meta

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaExportZipReaderTest {
    @Test
    fun extractsOnlyInboxThreadJsonAndKeepsEntryPath() {
        val first = """{"title":"Family","messages":[{"sender_name":"A","timestamp_ms":1700000000000,"content":"Hello"}]}"""
        val second = """{"title":"Work","messages":[{"sender_name":"B","timestamp_ms":1700000001000,"content":"Update"}]}"""
        val archive = zipOf(
            "your_instagram_activity/messages/inbox/family/message_1.json" to first,
            "your_facebook_activity/messages/inbox/work/message_1.json" to second,
            "your_instagram_activity/profile/profile.json" to """{"not":"a chat"}""",
            "your_instagram_activity/messages/inbox/family/photo.jpg" to "not-json"
        )

        val threads = MetaExportZipReader.extractThreads(archive)

        assertEquals(2, threads.size)
        assertEquals("your_instagram_activity/messages/inbox/family/message_1.json", threads[0].entryPath)
        assertEquals(first, threads[0].json)
        assertEquals("Work", MetaMessageExportParser.parse(threads[1].json, "fallback").title)
    }

    @Test
    fun rejectsZipWithoutSupportedInboxThreadFiles() {
        val archive = zipOf("your_instagram_activity/profile/profile.json" to """{"name":"A"}""")
        assertTrue(runCatching { MetaExportZipReader.extractThreads(archive) }.isFailure)
    }

    @Test
    fun rejectsOversizedArchiveBeforeInflating() {
        val oversized = ByteArray(MetaExportZipReader.MAX_ARCHIVE_BYTES + 1)
        assertTrue(runCatching { MetaExportZipReader.extractThreads(oversized) }.isFailure)
    }

    private fun zipOf(vararg files: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
