package app.socialos.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ContactImportSourcesDaoTest {
    @Test
    fun linkedImportSourcesUseStableBoundedPagesWithoutDuplicates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "contact-import-sources-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val archive = db.archiveDao()
            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("person-a", "Asha", 1L, 1L))
                archive.createContact(ContactIdentity("person-b", "Ravi", 1L, 1L))
                for (index in 1..55) {
                    val conversationKey = "source-chat-$index"
                    val importedAt = index.toLong()
                    archive.upsertConversation(
                        conversationKey,
                        if (index == 1) "Instagram" else "WhatsApp",
                        "Conversation $index",
                        importedAt,
                        importedAt
                    )
                    archive.insertImport(
                        SourceImport(
                            importId = "source-import-$index",
                            platform = if (index == 1) "Instagram" else "WhatsApp",
                            conversationKey = conversationKey,
                            sourceLabel = "export-$index.txt",
                            contentHash = "source-hash-$index",
                            importedAt = importedAt,
                            messageCount = index
                        )
                    )
                    archive.confirmParticipantContactLink(
                        ParticipantContactLink(conversationKey, "Asha $index", "person-a", importedAt)
                    )
                }
                archive.upsertConversation("source-chat-telegram", "Telegram", "Telegram chat", 56L, 56L)
                archive.insertImport(
                    SourceImport(
                        importId = "source-import-telegram",
                        platform = "Telegram",
                        conversationKey = "source-chat-telegram",
                        sourceLabel = "telegram-export.json",
                        contentHash = "source-hash-telegram",
                        importedAt = 56L,
                        messageCount = 1
                    )
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("source-chat-telegram", "Ravi", "person-b", 56L)
                )
            }

            assertEquals(listOf("Instagram", "WhatsApp"), DatabaseAccess.scope.withAccess {
                archive.contactImportPlatforms("person-a")
            })
            assertEquals(listOf("Telegram"), DatabaseAccess.scope.withAccess {
                archive.contactImportPlatforms("person-b")
            })

            val firstPage = DatabaseAccess.scope.withAccess {
                archive.contactImportSources("person-a", 11, 0)
            }
            val visibleFirstPage = firstPage.take(10)
            assertEquals(10, visibleFirstPage.size)
            assertEquals("source-import-55", visibleFirstPage.first().importId)
            assertEquals("source-import-46", visibleFirstPage.last().importId)
            assertEquals(11, firstPage.size) // one lookahead row confirms another page exists

            val secondPage = DatabaseAccess.scope.withAccess {
                archive.contactImportSources("person-a", 11, visibleFirstPage.size)
            }
            assertEquals(11, secondPage.size)
            assertEquals("source-import-45", secondPage.first().importId)
            assertTrue(visibleFirstPage.map { it.importId }.intersect(secondPage.take(10).map { it.importId }.toSet()).isEmpty())

            val finalPage = DatabaseAccess.scope.withAccess {
                archive.contactImportSources("person-a", 11, 50)
            }
            assertEquals(5, finalPage.size)
            assertEquals("source-import-1", finalPage.last().importId)

            val olderSourceSearch = DatabaseAccess.scope.withAccess {
                archive.searchContactImportSources("person-a", null, "export-1.txt", 11, 0)
            }
            assertEquals(listOf("source-import-1"), olderSourceSearch.map { it.importId })
            assertEquals(1, DatabaseAccess.scope.withAccess {
                archive.countContactImportSources("person-a", null, "export-1.txt")
            })
            assertTrue(DatabaseAccess.scope.withAccess {
                archive.searchContactImportSources("person-a", null, "%", 11, 0)
            }.isEmpty())
            assertEquals(0, DatabaseAccess.scope.withAccess {
                archive.countContactImportSources("person-a", "Telegram", "")
            })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun assistantChatTurnsSurviveSessionRefreshAndCanBeClearedForNewChat() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "local-ai-chat-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val archive = db.archiveDao()
            DatabaseAccess.scope.withAccess {
                archive.touchLocalAiChatSession("person:asha", "person", "Asha", 100L)
                archive.insertLocalAiChatTurn(
                    LocalAiChatTurn(sessionId = "person:asha", turnIndex = 0, isUser = true, content = "Help me understand this conversation.", createdAt = 101L)
                )
                archive.insertLocalAiChatTurn(
                    LocalAiChatTurn(sessionId = "person:asha", turnIndex = 1, isUser = false, content = "I can help you look at the evidence.", createdAt = 102L)
                )
                archive.touchLocalAiChatSession("person:asha", "person", "Asha", 200L)
            }
            val restored = DatabaseAccess.scope.withAccess { archive.localAiChatTurns("person:asha") }
            assertEquals(2, restored.size)
            assertEquals("Help me understand this conversation.", restored.first().content)
            assertEquals("I can help you look at the evidence.", restored.last().content)
            DatabaseAccess.scope.withAccess { archive.clearLocalAiChatTurns("person:asha") }
            assertTrue(DatabaseAccess.scope.withAccess { archive.localAiChatTurns("person:asha") }.isEmpty())
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }
    @Test
    fun explicitlyLinkedSelfAliasNeverAppearsAsAContactOrOtherPersonLink() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "self-identity-filter-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val archive = db.archiveDao()
            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("self-contact", "My Name", 1L, 1L))
                archive.createContact(ContactIdentity("friend-contact", "Asha", 1L, 1L))
                archive.upsertConversation("self-filter-chat", "WhatsApp", "Group chat", 1L, 1L)
                archive.saveAliases(
                    listOf(
                        ParticipantAlias("self-filter-chat", "Me", true, 2L),
                        ParticipantAlias("self-filter-chat", "Me alt", true, 3L),
                        ParticipantAlias("self-filter-chat", "Asha", false, 2L)
                    )
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("self-filter-chat", "Me", "self-contact", 2L)
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("self-filter-chat", "Asha", "friend-contact", 2L)
                )
                db.messageDao().insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "Me",
                        body = "A message written by the account owner",
                        receivedAt = 10L,
                        conversationKey = "self-filter-chat"
                    )
                )
                db.messageDao().insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "Asha",
                        body = "A message written by the friend",
                        receivedAt = 11L,
                        conversationKey = "self-filter-chat"
                    )
                )
            }

            assertEquals(listOf("friend-contact"), DatabaseAccess.scope.withAccess {
                archive.contacts().map { it.contactId }
            })
            assertEquals(listOf("friend-contact"), DatabaseAccess.scope.withAccess {
                archive.linkedParticipants().map { it.contactId }.distinct()
            })
            assertTrue(DatabaseAccess.scope.withAccess {
                archive.participantCandidates().none { it.senderLabel == "Me" }
            })
            assertTrue(DatabaseAccess.scope.withAccess {
                archive.incomingMessagesForContactAnalysis("self-contact", 10).isEmpty()
            })
            assertEquals(
                listOf("A message written by the friend"),
                DatabaseAccess.scope.withAccess {
                    archive.incomingMessagesForContactAnalysis("friend-contact", 10).map { it.body }
                }
            )
            assertTrue(DatabaseAccess.scope.withAccess {
                archive.contactMessagesPage("self-contact", 10, null, null).isEmpty()
            })
            assertEquals(
                listOf("A message written by the friend"),
                DatabaseAccess.scope.withAccess {
                    archive.contactMessagesPage("friend-contact", 10, null, null).map { it.body }
                }
            )
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }


    @Test
    fun postImportLookupReturnsOnlyDistinctExplicitlyLinkedPeople() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "post-import-linked-people-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val archive = db.archiveDao()
            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("person-a", "Asha", 1L, 1L))
                archive.createContact(ContactIdentity("person-b", "Ravi", 1L, 1L))
                archive.createContact(ContactIdentity("person-self", "Me", 1L, 1L))
                archive.upsertConversation("post-import-chat-a", "WhatsApp", "Chat A", 1L, 1L)
                archive.upsertConversation("post-import-chat-b", "Instagram", "Chat B", 1L, 1L)
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("post-import-chat-a", "Asha", "person-a", 2L)
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("post-import-chat-a", "Asha (work)", "person-a", 3L)
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("post-import-chat-a", "Ravi", "person-b", 4L)
                )
                archive.saveAliases(listOf(ParticipantAlias("post-import-chat-a", "Me", true, 6L)))
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("post-import-chat-a", "Me", "person-self", 6L)
                )
                archive.confirmParticipantContactLink(
                    ParticipantContactLink("post-import-chat-b", "Ravi", "person-b", 5L)
                )
            }

            assertEquals(
                listOf("person-a", "person-b"),
                DatabaseAccess.scope.withAccess {
                    archive.linkedContactIdsForConversation("post-import-chat-a")
                }
            )
            assertEquals(
                listOf("person-b"),
                DatabaseAccess.scope.withAccess {
                    archive.linkedContactIdsForConversation("post-import-chat-b")
                }
            )
            assertTrue(DatabaseAccess.scope.withAccess {
                archive.linkedContactIdsForConversation("unlinked-chat").isEmpty()
            })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }



    @Test
    fun promptContextIncludesOnlyLivePendingUpdateEvidenceAndHidesKeptProposals() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "prompt-pending-insight-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val archive = db.archiveDao()
            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("person-a", "Asha", 1L, 1L))
                archive.upsertConversation("prompt-context-chat", "WhatsApp", "Prompt context", 1L, 1L)
                val messageIds = (1..3).map { index ->
                    db.messageDao().insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "Asha",
                            body = "Coffee preference context message $index",
                            receivedAt = index.toLong(),
                            conversationKey = "prompt-context-chat"
                        )
                    )
                }
                archive.savePersonInsight(
                    PersonInsight(
                        insightId = "coffee-preference",
                        contactId = "person-a",
                        category = "Preference",
                        statement = "Prefers coffee",
                        confidence = 0.9f,
                        origin = "user_confirmed",
                        status = "active",
                        createdAt = 1L,
                        updatedAt = 1L,
                        lastObservedAt = 1L
                    )
                )
                archive.savePendingPersonInsightUpdate(
                    PendingPersonInsightUpdate(
                        insightId = "coffee-preference",
                        proposedStatement = "No longer prefers coffee",
                        confidence = 0.8f,
                        fingerprint = messageIds.joinToString(","),
                        observedAt = 3L,
                        status = "pending"
                    )
                )
                archive.savePendingPersonInsightUpdateEvidence(
                    messageIds.map { id ->
                        PendingPersonInsightUpdateEvidence(
                            insightId = "coffee-preference",
                            messageId = id,
                            conversationKey = "prompt-context-chat",
                            observedAt = id
                        )
                    }
                )
            }

            val promptContext = DatabaseAccess.scope.withAccess {
                archive.promptInsightsForContact("person-a").single()
            }
            assertEquals("Prefers coffee", promptContext.statement)
            assertEquals("user_confirmed", promptContext.origin)
            val pendingState = DatabaseAccess.scope.withAccess {
                archive.pendingUpdatesForContact("person-a").single().status to
                    archive.countLivePendingUpdateEvidence("coffee-preference")
            }
            assertEquals("pending", pendingState.first)
            assertEquals(3, pendingState.second)

            assertTrue(DatabaseAccess.scope.withAccess {
                archive.keepCurrentInsight("coffee-preference")
            })
            val kept = DatabaseAccess.scope.withAccess {
                archive.pendingUpdateForInsight("coffee-preference")
            }
            assertEquals("kept", kept?.status)
            val keptPromptContext = DatabaseAccess.scope.withAccess {
                archive.promptInsightsForContact("person-a").single()
            }
            assertEquals("Prefers coffee", keptPromptContext.statement)
            assertEquals("user_confirmed", keptPromptContext.origin)
            assertTrue(DatabaseAccess.scope.withAccess {
                archive.pendingUpdatesForContact("person-a").isEmpty()
            })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }


}
