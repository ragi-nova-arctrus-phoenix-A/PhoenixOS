package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonInsightAnalysisWorkQueueTest {
    @Test
    fun unchangedArchiveCursorDoesNotScheduleDuplicateAnalysis() {
        assertFalse(hasUnanalysedIncomingMessages(125L, 125L))
    }

    @Test
    fun newIncomingMessageSchedulesAnalysis() {
        assertTrue(hasUnanalysedIncomingMessages(125L, 126L))
    }

    @Test
    fun firstAnalysisIsScheduledForExistingHistory() {
        assertTrue(hasUnanalysedIncomingMessages(0L, 1L))
    }

    @Test
    fun emptyHistoryDoesNotScheduleAnalysis() {
        assertFalse(hasUnanalysedIncomingMessages(0L, 0L))
    }

    @Test
    fun deletedOrShrunkHistoryDoesNotMoveCursorBackwards() {
        assertFalse(hasUnanalysedIncomingMessages(126L, 125L))
    }
    @Test
    fun modelAnalysisCursorAdvancesByBoundedPagesAcrossTheWholeArchive() {
        val firstPage = nextPersonModelInsightCursor(0L, (1L..8L).toList(), 40L)
        assertEquals(8L, firstPage)
        assertTrue(hasUnanalysedIncomingMessages(firstPage, 40L))

        val secondPage = nextPersonModelInsightCursor(firstPage, (9L..16L).toList(), 40L)
        assertEquals(16L, secondPage)
        assertTrue(hasUnanalysedIncomingMessages(secondPage, 40L))
    }

    @Test
    fun modelPromptWindowAddsSixteenPrecedingMessagesAndKeepsNewPageChronological() {
        val precedingNewestFirst = (1L..16L).map { id ->
            app.socialos.data.SocialMessage(id, "Test", "Contact", "message-$id", id, "conversation", false)
        }.asReversed()
        val newPage = (17L..24L).map { id ->
            app.socialos.data.SocialMessage(id, "Test", "Contact", "message-$id", id, "conversation", false)
        }

        val promptMessages = personModelInsightPromptMessages(precedingNewestFirst, newPage)

        assertEquals((1L..24L).toList(), promptMessages.map { it.id })
        assertEquals(24, promptMessages.size)
    }

    @Test
    fun modelPromptWindowDeduplicatesOverlappingIdsWithoutChangingNewPageOrder() {
        val duplicate = app.socialos.data.SocialMessage(8L, "Test", "Contact", "newer-copy", 80L, "conversation", false)
        val preceding = listOf(
            app.socialos.data.SocialMessage(8L, "Test", "Contact", "old-copy", 8L, "conversation", false),
            app.socialos.data.SocialMessage(7L, "Test", "Contact", "message-7", 7L, "conversation", false)
        )
        val page = listOf(duplicate, app.socialos.data.SocialMessage(9L, "Test", "Contact", "message-9", 90L, "conversation", false))

        val promptMessages = personModelInsightPromptMessages(preceding, page)

        assertEquals(listOf(7L, 8L, 9L), promptMessages.map { it.id })
        assertEquals("newer-copy", promptMessages[1].body)
    }

    @Test
    fun emptyModelPageAdvancesToNewestKnownMessageInsteadOfStalling() {
        assertEquals(20L, nextPersonModelInsightCursor(12L, emptyList(), 20L))
    }

    @Test
    fun modelAnalysisCursorNeverMovesBackwardsWhenHistoryShrinks() {
        assertEquals(20L, nextPersonModelInsightCursor(20L, listOf(18L, 19L), 19L))
    }

    @Test
    fun relevantMemoriesPreferFactsMatchingTheCurrentPage() {
        val candidates = listOf(
            app.socialos.data.PersonInsightPromptContext("Preference", "Usually chooses quiet cafes", 0.8f, "observed"),
            app.socialos.data.PersonInsightPromptContext("Plan", "Preparing for a mathematics exam", 0.8f, "observed"),
            app.socialos.data.PersonInsightPromptContext("Topic", "Enjoys weekend cycling", 0.8f, "observed")
        )
        val messages = listOf(app.socialos.data.SocialMessage(31L, "Test", "Contact", "I have my maths exam next week", 31L, "conversation", false))
        assertEquals("Preparing for a mathematics exam", selectRelevantPersonMemories(candidates, messages).first().statement)
    }

    @Test
    fun confirmedMemoriesOutrankMoreRelevantMachineObservations() {
        val candidates = listOf(
            app.socialos.data.PersonInsightPromptContext("Preference", "Likes quiet places", 0.8f, "user_confirmed"),
            app.socialos.data.PersonInsightPromptContext("Plan", "Mathematics exam preparation", 0.8f, "observed")
        )
        val messages = listOf(app.socialos.data.SocialMessage(32L, "Test", "Contact", "maths exam tomorrow", 32L, "conversation", false))
        assertEquals("Likes quiet places", selectRelevantPersonMemories(candidates, messages).first().statement)
    }

    @Test
    fun relevantMemorySelectionIsBoundedAndKeepsDaoOrderForTies() {
        val candidates = (1..9).map { app.socialos.data.PersonInsightPromptContext("Topic", "Music interest $it", 0.7f, "observed") }
        val messages = listOf(app.socialos.data.SocialMessage(33L, "Test", "Contact", "music songs", 33L, "conversation", false))
        val selected = selectRelevantPersonMemories(candidates, messages, limit = 6)
        assertEquals(6, selected.size)
        assertEquals(candidates.take(6), selected)
    }

    @Test
    fun noUsefulPageTermsFallsBackToStableDaoPriorityOrder() {
        val candidates = listOf(
            app.socialos.data.PersonInsightPromptContext("Preference", "Quiet places", 0.8f, "user_confirmed"),
            app.socialos.data.PersonInsightPromptContext("Topic", "Weekend cycling", 0.7f, "observed")
        )
        val messages = listOf(app.socialos.data.SocialMessage(34L, "Test", "Contact", "ok", 34L, "conversation", false))
        assertEquals(candidates, selectRelevantPersonMemories(candidates, messages))
    }


    @Test
    fun relevantMemorySelectionBalancesPageRelevanceWithTopicDiversity() {
        val candidates = listOf(
            app.socialos.data.PersonInsightPromptContext(
                "Topic", "Enjoys indie music concerts", 0.8f, "observed"
            ),
            app.socialos.data.PersonInsightPromptContext(
                "Topic", "Listens to music albums and playlists", 0.8f, "observed"
            ),
            app.socialos.data.PersonInsightPromptContext(
                "Activity", "Likes weekend cycling routes", 0.8f, "observed"
            )
        )
        val messages = listOf(
            app.socialos.data.SocialMessage(
                35L, "Test", "Contact", "music concerts albums playlists cycling routes",
                35L, "conversation", false
            )
        )

        val selected = selectRelevantPersonMemories(candidates, messages, limit = 2)

        assertEquals(
            listOf("Listens to music albums and playlists", "Likes weekend cycling routes"),
            selected.map { it.statement }
        )
    }
}
