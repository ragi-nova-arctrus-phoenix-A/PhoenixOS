package app.socialos.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DurableAnalysisQueueDaoTest {
    @Test
    fun failedWorkBacksOffAndDoesNotStarveOtherConversationsOrPeople() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "durable-queue-retry-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val archive = db.archiveDao()
            val messages = db.messageDao()

            DatabaseAccess.scope.withAccess {
                archive.enqueueConversationMemoryWork(ConversationMemoryWork("conversation-a", 1L))
                archive.enqueueConversationMemoryWork(ConversationMemoryWork("conversation-b", 2L))

                archive.createContact(ContactIdentity("person-a", "Asha", 1L, 1L))
                archive.createContact(ContactIdentity("person-b", "Ravi", 1L, 1L))
                archive.upsertConversation("person-chat-a", "WhatsApp", "Asha chat", 1L, 1L)
                archive.upsertConversation("person-chat-b", "WhatsApp", "Ravi chat", 1L, 1L)
                messages.insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "Asha",
                        body = "Asha message",
                        receivedAt = 1_700_000_000_001L,
                        conversationKey = "person-chat-a"
                    )
                )
                messages.insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "Ravi",
                        body = "Ravi message",
                        receivedAt = 1_700_000_000_002L,
                        conversationKey = "person-chat-b"
                    )
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("person-chat-a", "Asha", "person-a", 1L)
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("person-chat-b", "Ravi", "person-b", 1L)
                )
                archive.insertPersonInsightAnalysisWork(PersonInsightAnalysisWork("person-a", 1L))
                archive.insertPersonInsightAnalysisWork(PersonInsightAnalysisWork("person-b", 2L))
            }

            val failureTime = 1_000_000L
            val firstConversation = DatabaseAccess.scope.withAccess {
                archive.pendingConversationMemoryWork(1, failureTime).single().conversationKey
            }
            assertEquals("conversation-a", firstConversation)
            DatabaseAccess.scope.withAccess {
                archive.recordConversationMemoryWorkFailure(firstConversation, failureTime)
                // Startup reconciliation may enqueue the same key again; it must not reset
                // the existing failure count or make the item immediately eligible.
                archive.enqueueConversationMemoryWork(
                    ConversationMemoryWork("conversation-a", failureTime + 1L)
                )
            }
            assertEquals(
                "conversation-b",
                DatabaseAccess.scope.withAccess {
                    archive.pendingConversationMemoryWork(1, failureTime).single().conversationKey
                }
            )
            assertEquals(
                emptyList<String>(),
                DatabaseAccess.scope.withAccess {
                    archive.pendingConversationMemoryWork(2, failureTime + 119_999L).map { it.conversationKey }
                        .filter { it == "conversation-a" }
                }
            )
            DatabaseAccess.scope.withAccess { archive.completeConversationMemoryWork("conversation-b") }
            assertEquals(
                "conversation-a",
                DatabaseAccess.scope.withAccess {
                    archive.pendingConversationMemoryWork(1, failureTime + 120_000L).single().conversationKey
                }
            )

            // A message can arrive after the indexer reads its final empty page but before
            // the worker removes its queue row. Completion must be conditional on the cursor.
            val raceMessageId = DatabaseAccess.scope.withAccess {
                messages.insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "New sender",
                        body = "Arrived during drain",
                        receivedAt = 1_700_000_000_003L,
                        conversationKey = "race-chat"
                    )
                )
            }
            DatabaseAccess.scope.withAccess {
                archive.enqueueConversationMemoryWork(ConversationMemoryWork("race-chat", 3L))
                assertEquals(0, archive.completeConversationMemoryWork("race-chat"))
                archive.advanceConversationMemoryIndexBatch("race-chat", raceMessageId, 1, failureTime)
                assertEquals(1, archive.completeConversationMemoryWork("race-chat"))
            }

            val firstPerson = DatabaseAccess.scope.withAccess {
                archive.pendingPersonInsightAnalysisWork(1, failureTime).single().contactId
            }
            assertEquals("person-a", firstPerson)
            DatabaseAccess.scope.withAccess {
                archive.recordPersonInsightAnalysisFailure(firstPerson, failureTime)
                // A fresh import refreshes queue priority, but preserves the retry window.
                archive.refreshPersonInsightAnalysisEnqueueTime("person-a", failureTime + 1L)
            }
            assertEquals(
                "person-b",
                DatabaseAccess.scope.withAccess {
                    archive.pendingPersonInsightAnalysisWork(1, failureTime).single().contactId
                }
            )
            val personBCursor = DatabaseAccess.scope.withAccess {
                archive.latestIncomingMessageIdForPersonAnalysis("person-b")
            }
            DatabaseAccess.scope.withAccess {
                archive.completePersonInsightAnalysisWork("person-b", personBCursor, failureTime)
            }
            assertEquals(
                "person-a",
                DatabaseAccess.scope.withAccess {
                    archive.pendingPersonInsightAnalysisWork(1, failureTime + 120_000L).single().contactId
                }
            )

            // Model-backed People analysis must traverse every incoming message in
            // stable, bounded pages instead of selecting a fixed-size sample.
            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("person-c", "Meera", 1L, 1L))
                archive.upsertConversation("person-chat-c", "WhatsApp", "Meera chat", 1L, 1L)
                repeat(20) { index ->
                    messages.insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "Meera",
                            body = "Message ${index + 1}",
                            receivedAt = 1_700_000_100_000L + index,
                            conversationKey = "person-chat-c"
                        )
                    )
                }
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("person-chat-c", "Meera", "person-c", 1L)
                )
                archive.insertPersonModelInsightWork(PersonModelInsightWork("person-c", failureTime))
            }

            val modelFirstPage = DatabaseAccess.scope.withAccess {
                archive.incomingMessagesForContactAnalysisAfterId("person-c", 0L, 8)
            }
            assertEquals(8, modelFirstPage.size)
            assertEquals(true, modelFirstPage.zipWithNext().all { (left, right) -> left.id < right.id })
            DatabaseAccess.scope.withAccess {
                archive.completePersonModelInsightWork("person-c", modelFirstPage.last().id, failureTime + 1L)
            }
            val modelSecondPage = DatabaseAccess.scope.withAccess {
                archive.incomingMessagesForContactAnalysisAfterId("person-c", modelFirstPage.last().id, 8)
            }
            assertEquals(8, modelSecondPage.size)
            DatabaseAccess.scope.withAccess {
                archive.completePersonModelInsightWork("person-c", modelSecondPage.last().id, failureTime + 2L)
            }
            val modelFinalPage = DatabaseAccess.scope.withAccess {
                archive.incomingMessagesForContactAnalysisAfterId("person-c", modelSecondPage.last().id, 8)
            }
            assertEquals(4, modelFinalPage.size)
            assertEquals(20, DatabaseAccess.scope.withAccess {
                archive.countIncomingMessagesForContactAnalysis("person-c")
            })
            val finalPageContext = DatabaseAccess.scope.withAccess {
                archive.incomingMessagesForContactAnalysisBeforeId("person-c", modelFinalPage.first().id, 2)
            }
            assertEquals(2, finalPageContext.size)
            assertEquals(modelSecondPage.takeLast(2).map { it.id }, finalPageContext.map { it.id })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }
}
