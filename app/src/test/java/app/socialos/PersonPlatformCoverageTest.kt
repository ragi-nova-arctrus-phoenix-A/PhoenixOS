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
        importedAt = 1L,
        messageCount = 10,
        conversationLabel = conversation,
        senderLabel = "Asha"
    )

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
                PersonPlatformCoverage("Instagram", 1),
                PersonPlatformCoverage("WhatsApp", 2)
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

        assertEquals(listOf("Instagram", "whatsapp"), summaries.map { it.platform })
        assertEquals(2, summaries.last().sourceFileCount)
    }
}
