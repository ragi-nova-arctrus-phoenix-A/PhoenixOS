package app.socialos.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ConversationDeletionTest {
    @Test
    fun deletesConversationAndDerivedEvidenceButPreservesOtherPeopleAndChats() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "conversation-delete-${UUID.randomUUID()}.db"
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
            var deletedMessageId = 0L

            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("person-a", "Asha", 1L, 1L))
                archive.createContact(ContactIdentity("person-b", "Ravi", 1L, 1L))
                archive.upsertConversation("chat-a", "WhatsApp", "Family group", 1L, 2L)
                archive.upsertConversation("chat-b", "WhatsApp", "Work group", 1L, 2L)
                archive.insertImport(SourceImport("import-a", "WhatsApp", "chat-a", "family.txt", "hash-a", 2L, 1))
                archive.insertImport(SourceImport("import-b", "WhatsApp", "chat-b", "work.txt", "hash-b", 2L, 1))
                archive.upsertParticipants(listOf(
                    ConversationParticipant("chat-a", "Asha", 1),
                    ConversationParticipant("chat-b", "Ravi", 1)
                ))
                archive.saveAliases(listOf(ParticipantAlias("chat-a", "Asha", false, 2L)))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-a", "Asha", "person-a", 2L))
                archive.saveRelationshipLink(RelationshipLink("person-a", "person-b", "Friend", "Manually confirmed", 2L))

                deletedMessageId = messages.insert(
                    SocialMessage(platform = "WhatsApp", sender = "Asha", body = "Meet at seven", receivedAt = 3L, conversationKey = "chat-a")
                )
                val retainedMessageId = messages.insert(
                    SocialMessage(platform = "WhatsApp", sender = "Ravi", body = "Project update", receivedAt = 4L, conversationKey = "chat-b")
                )
                assertTrue(deletedMessageId > 0L)
                assertTrue(retainedMessageId > 0L)
                archive.linkMessageSource(MessageSource(deletedMessageId, "import-a"))
                archive.linkMessageSource(MessageSource(retainedMessageId, "import-b"))
                archive.saveArchivedAttachment(
                    ArchivedAttachment(
                        attachmentId = "attachment-chat-a",
                        messageId = deletedMessageId,
                        conversationKey = "chat-a",
                        senderLabel = "Asha",
                        platform = "WhatsApp",
                        mimeType = "image/jpeg",
                        fileName = "photo.jpg",
                        sizeBytes = 1024L,
                        durationMillis = null,
                        width = 640,
                        height = 480,
                        sourceUri = null,
                        analysisState = "analysed",
                        createdAt = 3L
                    )
                )
                archive.saveMediaObservation(
                    MediaObservation(
                        observationId = "observation-chat-a",
                        attachmentId = "attachment-chat-a",
                        category = "image",
                        description = "A locally analysed image",
                        transcript = null,
                        analyzerId = "test",
                        createdAt = 3L
                    )
                )

                val insight = PersonInsight("insight-a", "person-a", "Recurring topic", "Discusses plans", 0.8f, "observed", "active", 1L, 2L, 2L)
                archive.savePersonInsight(insight)
                archive.addPersonInsightEvidence(PersonInsightEvidence("insight-a", deletedMessageId, "chat-a", 3L))
                archive.savePendingPersonInsightUpdate(PendingPersonInsightUpdate("insight-a", "Updated plan", 0.9f, deletedMessageId.toString(), 4L, "pending"))
                archive.savePendingPersonInsightUpdateEvidence(listOf(PendingPersonInsightUpdateEvidence("insight-a", deletedMessageId, "chat-a", 4L)))
                archive.recordConversationMemoryBatch("chat-a", listOf(ConversationMemoryMessageTerms(deletedMessageId, 3L, listOf("meeting"))))
                messages.saveWritingStyleReview(WritingStyleReview(retainedMessageId, "approved", 4L))
                archive.touchLocalAiChatSession("conversation:chat-a", "conversation", "Family group", 4L)
                archive.touchLocalAiChatSession("person:person-a", "person", "Asha", 4L)
                archive.touchLocalAiChatSession("all-conversations", "all", "All imported conversations", 4L)
                archive.touchLocalAiChatSession("conversation:chat-b", "conversation", "Work group", 4L)
                archive.insertLocalAiChatTurn(LocalAiChatTurn(sessionId = "conversation:chat-a", turnIndex = 0, isUser = true, content = "Private chat content", createdAt = 4L))
                archive.insertLocalAiChatTurn(LocalAiChatTurn(sessionId = "person:person-a", turnIndex = 0, isUser = false, content = "Person context", createdAt = 4L))
                archive.insertLocalAiChatTurn(LocalAiChatTurn(sessionId = "all-conversations", turnIndex = 0, isUser = false, content = "Combined context", createdAt = 4L))
                archive.insertLocalAiChatTurn(LocalAiChatTurn(sessionId = "conversation:chat-b", turnIndex = 0, isUser = true, content = "Other chat", createdAt = 4L))
            }

            val deletedCount = DatabaseAccess.scope.withAccess {
                archive.deleteConversationData("chat-a")
            }
            assertEquals(1, deletedCount)

            DatabaseAccess.scope.withAccess {
                val sql = db.openHelper.readableDatabase
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM conversations WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM source_imports WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM social_messages WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM archived_attachments WHERE attachmentId='attachment-chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM media_observations WHERE observationId='observation-chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM message_sources WHERE importId='import-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM conversation_participants WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM participant_aliases WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM participant_contact_links WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM person_insight_evidence WHERE insightId='insight-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM pending_person_insight_update_evidence WHERE insightId='insight-a'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM pending_person_insight_updates WHERE insightId='insight-a' AND status='dismissed'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM conversation_memory_evidence WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM conversation_memory_terms WHERE conversationKey='chat-a'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM conversation_memory_index WHERE conversationKey='chat-a'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM writing_style_reviews"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM social_messages WHERE conversationKey='chat-b'"))
                assertEquals(2, count(sql, "SELECT COUNT(*) FROM contact_identities"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM relationship_links"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM local_ai_chat_sessions"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM local_ai_chat_turns"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM local_ai_chat_turns WHERE sessionId='conversation:chat-b'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM person_insights WHERE insightId='insight-a'"))
                assertNull(archive.deleteConversationData("missing-chat"))
            }
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun importProvenanceIsScopedToConversationAndNewestFirst() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "conversation-provenance-${UUID.randomUUID()}.db"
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
                archive.upsertConversation("chat-a", "Instagram", "Asha", 1L, 3L)
                archive.upsertConversation("chat-b", "Messenger", "Work", 1L, 3L)
                archive.insertImport(SourceImport("old", "Instagram", "chat-a", "messages_old.json", "hash-old", 2L, 12))
                archive.insertImport(SourceImport("new", "Instagram", "chat-a", "messages_new.json", "hash-new", 3L, 4))
                archive.insertImport(SourceImport("other", "Messenger", "chat-b", "messages_other.json", "hash-other", 4L, 7))
            }
            val sources = DatabaseAccess.scope.withAccess { archive.importsForConversation("chat-a") }
            assertEquals(listOf("messages_new.json", "messages_old.json"), sources.map { it.sourceLabel })
            assertEquals(listOf(4, 12), sources.map { it.messageCount })
            assertTrue(sources.all { it.conversationKey == "chat-a" })
            assertTrue(DatabaseAccess.scope.withAccess { archive.importsForConversation("chat-missing") }.isEmpty())
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun personProfileSourcesRequireConfirmedNonSelfSenderLinks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "person-source-provenance-${UUID.randomUUID()}.db"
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
                archive.upsertConversation("chat-a", "Instagram", "Family", 1L, 3L)
                archive.upsertConversation("chat-b", "Messenger", "Self chat", 1L, 3L)
                archive.insertImport(SourceImport("source-a", "Instagram", "chat-a", "message_1.json", "hash-a", 2L, 5))
                archive.insertImport(SourceImport("source-b", "Messenger", "chat-b", "message_1.json", "hash-b", 3L, 8))
                archive.saveAliases(listOf(
                    ParticipantAlias("chat-a", "Asha", false, 2L),
                    ParticipantAlias("chat-b", "Ravi", true, 3L)
                ))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-a", "Asha", "person-a", 2L))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-b", "Ravi", "person-b", 3L))
            }

            val sources = DatabaseAccess.scope.withAccess { archive.contactImportSources("person-a", 50, 0) }
            assertEquals(1, sources.size)
            assertEquals("message_1.json", sources.single().sourceLabel)
            assertEquals("Family", sources.single().conversationLabel)
            assertEquals("Asha", sources.single().senderLabel)
            assertTrue(DatabaseAccess.scope.withAccess { archive.contactImportSources("person-b", 50, 0) }.isEmpty())
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun deletingOneSourceKeepsSharedMessagesAndCleansOnlyOrphanedEvidence() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "source-delete-${UUID.randomUUID()}.db"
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
            var sharedId = 0L
            var uniqueFirstId = 0L
            var uniqueSecondId = 0L
            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("person-a", "Asha", 1L, 1L))
                archive.createContact(ContactIdentity("person-b", "Ravi", 1L, 1L))
                archive.upsertConversation("shared-chat", "WhatsApp", "Shared conversation", 100L, 200L)
                archive.insertImport(SourceImport("source-one", "WhatsApp", "shared-chat", "first.txt", "hash-one", 100L, 2))
                archive.insertImport(SourceImport("source-two", "WhatsApp", "shared-chat", "second.txt", "hash-two", 200L, 2))
                archive.saveAliases(listOf(
                    ParticipantAlias("shared-chat", "Asha", false, 1L),
                    ParticipantAlias("shared-chat", "Temporary", false, 1L),
                    ParticipantAlias("shared-chat", "Ravi", false, 1L)
                ))
                archive.confirmParticipantContactLink(ParticipantContactLink("shared-chat", "Asha", "person-a", 1L))
                archive.confirmParticipantContactLink(ParticipantContactLink("shared-chat", "Temporary", "person-b", 1L))
                archive.saveRelationshipLink(RelationshipLink("person-a", "person-b", "Friend", "Manual link", 1L))

                sharedId = messages.insert(SocialMessage(platform = "WhatsApp", sender = "Asha", body = "Shared meeting plan", receivedAt = 10L, conversationKey = "shared-chat"))
                uniqueFirstId = messages.insert(SocialMessage(platform = "WhatsApp", sender = "Temporary", body = "Only in first source", receivedAt = 11L, conversationKey = "shared-chat"))
                uniqueSecondId = messages.insert(SocialMessage(platform = "WhatsApp", sender = "Ravi", body = "Only in second source", receivedAt = 12L, conversationKey = "shared-chat"))
                archive.linkMessageSource(MessageSource(sharedId, "source-one"))
                archive.linkMessageSource(MessageSource(sharedId, "source-two"))
                archive.linkMessageSource(MessageSource(uniqueFirstId, "source-one"))
                archive.linkMessageSource(MessageSource(uniqueSecondId, "source-two"))
                archive.upsertParticipants(listOf(
                    ConversationParticipant("shared-chat", "Asha", 1),
                    ConversationParticipant("shared-chat", "Temporary", 1),
                    ConversationParticipant("shared-chat", "Ravi", 1)
                ))

                archive.savePersonInsight(PersonInsight("source-insight", "person-a", "Plans", "Discusses plans", 0.8f, "observed", "active", 1L, 2L, 2L))
                archive.addPersonInsightEvidence(PersonInsightEvidence("source-insight", sharedId, "shared-chat", 10L))
                archive.addPersonInsightEvidence(PersonInsightEvidence("source-insight", uniqueFirstId, "shared-chat", 11L))
                archive.savePersonInsight(PersonInsight("source-only-insight", "person-b", "Temporary topic", "Only supported by removed source", 0.7f, "observed", "active", 1L, 2L, 2L))
                archive.addPersonInsightEvidence(PersonInsightEvidence("source-only-insight", uniqueFirstId, "shared-chat", 11L))
                archive.saveArchivedAttachment(ArchivedAttachment("shared-attachment", sharedId, "shared-chat", "Asha", "WhatsApp", "image/jpeg", "shared.jpg", 1024L, null, 100, 100, null, "analyzed", 10L))
                archive.saveMediaObservation(MediaObservation("shared-observation", "shared-attachment", "image", "Shared image", null, "test", 10L))
                archive.saveArchivedAttachment(ArchivedAttachment("orphan-attachment", uniqueFirstId, "shared-chat", "Temporary", "WhatsApp", "image/jpeg", "orphan.jpg", 1024L, null, 100, 100, null, "analyzed", 11L))
                archive.saveMediaObservation(MediaObservation("orphan-observation", "orphan-attachment", "image", "Orphan image", null, "test", 11L))
                messages.saveWritingStyleReview(WritingStyleReview(uniqueFirstId, "approved", 12L))
                archive.savePendingPersonInsightUpdate(PendingPersonInsightUpdate("source-insight", "A new plan", 0.9f, uniqueFirstId.toString(), 12L, "pending"))
                archive.savePendingPersonInsightUpdateEvidence(listOf(PendingPersonInsightUpdateEvidence("source-insight", uniqueFirstId, "shared-chat", 12L)))
                archive.recordConversationMemoryBatch("shared-chat", listOf(
                    ConversationMemoryMessageTerms(sharedId, 10L, listOf("meeting")),
                    ConversationMemoryMessageTerms(uniqueFirstId, 11L, listOf("meeting")),
                    ConversationMemoryMessageTerms(uniqueSecondId, 12L, listOf("meeting"))
                ))
            }

            val preview = DatabaseAccess.scope.withAccess {
                archive.sourceImportDeletionPreview("source-one")
            }
            assertEquals(SourceImportDeletionPreview(1, 1), preview)

            val result = DatabaseAccess.scope.withAccess {
                archive.deleteSourceImportData("source-one")
            }
            assertEquals(SourceImportDeletionResult(1, 1, false), result)

            DatabaseAccess.scope.withAccess {
                val sql = db.openHelper.readableDatabase
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM source_imports WHERE importId='source-one'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM source_imports WHERE importId='source-two'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM social_messages WHERE id=$sharedId"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM social_messages WHERE id=$uniqueFirstId"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM social_messages WHERE id=$uniqueSecondId"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM archived_attachments WHERE attachmentId='shared-attachment'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM archived_attachments WHERE attachmentId='orphan-attachment'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM media_observations WHERE observationId='shared-observation'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM media_observations WHERE observationId='orphan-observation'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM writing_style_reviews WHERE messageId=$uniqueFirstId"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM message_sources WHERE messageId=$sharedId AND importId='source-two'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM message_sources WHERE importId='source-one'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM conversation_participants WHERE conversationKey='shared-chat' AND senderLabel='Asha' AND messageCount=1"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM conversation_participants WHERE conversationKey='shared-chat' AND senderLabel='Temporary'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM participant_aliases WHERE conversationKey='shared-chat' AND senderLabel='Asha'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM participant_aliases WHERE conversationKey='shared-chat' AND senderLabel='Temporary'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM participant_contact_links WHERE conversationKey='shared-chat' AND senderLabel='Asha'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM participant_contact_links WHERE conversationKey='shared-chat' AND senderLabel='Temporary'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM person_insight_evidence WHERE insightId='source-insight' AND messageId=$sharedId"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM person_insight_evidence WHERE insightId='source-insight' AND messageId=$uniqueFirstId"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM person_insights WHERE insightId='source-only-insight' AND status='evidence_unavailable'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM person_insight_evidence WHERE insightId='source-only-insight'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM pending_person_insight_updates WHERE insightId='source-insight' AND status='dismissed'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM pending_person_insight_update_evidence WHERE insightId='source-insight'"))
                assertEquals(2, count(sql, "SELECT indexedMessageCount FROM conversation_memory_index WHERE conversationKey='shared-chat'"))
                assertEquals(2, count(sql, "SELECT occurrenceCount FROM conversation_memory_terms WHERE conversationKey='shared-chat' AND term='meeting'"))
                assertEquals(200, count(sql, "SELECT firstImportedAt FROM conversations WHERE conversationKey='shared-chat'"))
                assertEquals(200, count(sql, "SELECT lastImportedAt FROM conversations WHERE conversationKey='shared-chat'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM relationship_links WHERE personAId='person-a' AND personBId='person-b'"))
                assertEquals(2, count(sql, "SELECT COUNT(*) FROM contact_identities"))
            }

            val remainingPreview = DatabaseAccess.scope.withAccess {
                archive.sourceImportDeletionPreview("source-two")
            }
            assertEquals(SourceImportDeletionPreview(2, 0), remainingPreview)

            val finalResult = DatabaseAccess.scope.withAccess {
                archive.deleteSourceImportData("source-two")
            }
            assertEquals(SourceImportDeletionResult(2, 0, true), finalResult)
            DatabaseAccess.scope.withAccess {
                val sql = db.openHelper.readableDatabase
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM conversations WHERE conversationKey='shared-chat'"))
                assertEquals(0, count(sql, "SELECT COUNT(*) FROM social_messages WHERE conversationKey='shared-chat'"))
                assertEquals(1, count(sql, "SELECT COUNT(*) FROM relationship_links"))
                assertEquals(2, count(sql, "SELECT COUNT(*) FROM contact_identities"))
            }
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }


    @Test
    fun localAiPersonContextIncludesOnlyConfirmedOrLiveEvidenceInsights() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "person-context-${UUID.randomUUID()}.db"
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
                archive.createContact(ContactIdentity("person-a", "Asha", 1L, 1L))
                archive.createContact(ContactIdentity("person-b", "Ravi", 1L, 1L))
                archive.upsertConversation("person-chat", "WhatsApp", "Asha chat", 1L, 2L)
                val liveMessageId = messages.insert(
                    SocialMessage(platform = "WhatsApp", sender = "Asha", body = "Planning a trip", receivedAt = 3L, conversationKey = "person-chat")
                )
                archive.savePersonInsight(PersonInsight("confirmed-note", "person-a", "Preference", "Prefers quiet cafes", 1.0f, "user_confirmed", "active", 1L, 2L, 2L))
                archive.savePersonInsight(PersonInsight("live-observation", "person-a", "Topic", "Often discusses hiking", 0.7f, "observed", "active", 1L, 2L, 2L))
                archive.addPersonInsightEvidence(PersonInsightEvidence("live-observation", liveMessageId, "person-chat", 3L))
                archive.savePersonInsight(PersonInsight("stale-observation", "person-a", "Topic", "Old unsupported statement", 0.9f, "observed", "active", 1L, 2L, 2L))
                archive.savePersonInsight(PersonInsight("other-person-note", "person-b", "Preference", "Likes cycling", 1.0f, "user_confirmed", "active", 1L, 2L, 2L))
            }

            val contextNotes = DatabaseAccess.scope.withAccess {
                archive.promptInsightsForContact("person-a")
            }
            assertEquals(listOf("confirmed-note", "live-observation"), contextNotes.map {
                if (it.origin == "user_confirmed") "confirmed-note" else "live-observation"
            })
            assertTrue(contextNotes.none { it.statement == "Old unsupported statement" })
            assertTrue(contextNotes.none { it.statement == "Likes cycling" })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }

    private fun count(database: SupportSQLiteDatabase, query: String): Int =
        database.query(query).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getInt(0)
        }
}
