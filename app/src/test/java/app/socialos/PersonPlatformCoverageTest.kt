package app.socialos

import app.socialos.data.ContactSourceImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonPlatformCoverageTest {
    private fun source(
        importId: String,
        platform: String,
        conversation: String
    ) = ContactSourceImport(
        importId = importId,
        platform = platform,
        sourceLabel = "$importId.txt",
        importedAt = when (importId) { "wa-1" -> 100L; "wa-2" -> 200L; "ig-1" -> 150L; else -> 1L },
        messageCount = when (importId) { "wa-1" -> 10; "wa-2" -> 20; "ig-1" -> 5; else -> 10 },
        conversationLabel = conversation,
        senderLabel = "Asha"
    )

    @Test
    fun sourceFilterIsCaseInsensitiveAndPreservesNewestFirstOrder() {
        val sources = listOf(
            source("wa-2", "WhatsApp", "Work"),
            source("ig-1", "Instagram", "Asha Instagram"),
            source("wa-1", "whatsapp", "Family")
        )

        assertEquals(sources, filterPersonImportSources(sources, null))
        assertEquals(sources, filterPersonImportSources(sources, "All"))
        assertEquals(listOf(sources[0], sources[2]), filterPersonImportSources(sources, "WHATSAPP"))
        assertTrue(filterPersonImportSources(sources, "Telegram").isEmpty())
    }

    @Test
    fun sourceSearchMatchesFileConversationSenderPlatformAndImportId() {
        val sources = listOf(
            source("wa-2", "WhatsApp", "Work"),
            source("ig-1", "Instagram", "Asha Instagram"),
            source("wa-1", "WhatsApp", "Family")
        )

        assertEquals(listOf(sources[0]), filterPersonImportSources(sources, null, "work"))
        assertEquals(listOf(sources[1]), filterPersonImportSources(sources, "Instagram", "asha"))
        assertEquals(listOf(sources[2]), filterPersonImportSources(sources, "WhatsApp", "wa-1"))
        assertEquals(listOf(sources[0], sources[2]), filterPersonImportSources(sources, null, "wa-"))
        assertEquals(emptyList<ContactSourceImport>(), filterPersonImportSources(sources, "Telegram", "work"))
        assertEquals(sources, filterPersonImportSources(sources, null, "  "))
    }

    @Test
    fun groupsSourceFilesByPlatformAndCountsEachImportOnce() {
        val summaries = summarizePersonPlatformCoverage(
            listOf(
                source("wa-1", "WhatsApp", "Family"),
                source("wa-1", "WhatsApp", "Family"),
                source("wa-2", "WhatsApp", "Work"),
                source("ig-1", "Instagram", "Asha Instagram")
            )
        )

        assertEquals(
            listOf(
                PersonPlatformCoverage("Instagram", 1, 5, 150L),
                PersonPlatformCoverage("WhatsApp", 2, 30, 200L)
            ),
            summaries
        )
    }

    @Test
    fun ignoresBlankPlatformsAndBlankImportIds() {
        val summaries = summarizePersonPlatformCoverage(
            listOf(
                source(" ", "WhatsApp", "Chat"),
                source("ig-1", " ", "Chat")
            )
        )

        assertTrue(summaries.isEmpty())
    }

    @Test
    fun platformGroupingIsCaseInsensitiveAndSorted() {
        val summaries = summarizePersonPlatformCoverage(
            listOf(
                source("wa-1", "whatsapp", "Chat A"),
                source("wa-2", "WhatsApp", "Chat B"),
                source("ig-1", "Instagram", "Chat C")
            )
        )

        assertEquals(listOf("Instagram", "WhatsApp"), summaries.map { it.platform })
        assertEquals(2, summaries.last().sourceFileCount)
        assertEquals(30, summaries.last().exportedMessageCount)
        assertEquals(200L, summaries.last().latestImportAt)
    }
}
