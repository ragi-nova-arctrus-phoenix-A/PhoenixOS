package app.socialos.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.socialos.escapeSqlLikeQuery
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ContactMessageSearchDaoTest {
    @Test
    fun searchesEntireConfirmedHistoryWithDirectionAndLiteralWildcardFilters() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "contact-message-search-${UUID.randomUUID()}.db"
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
                archive.upsertConversation("chat-a", "WhatsApp", "Asha chat", 1L, 40L)
                archive.upsertConversation("chat-b", "WhatsApp", "Ravi chat", 1L, 40L)
                archive.upsertConversation("chat-instagram", "Instagram", "Asha Instagram", 1L, 40L)
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-a", "Asha", "person-a", 2L))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-b", "Ravi", "person-b", 2L))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-instagram", "Asha IG", "person-a", 2L))

                for (index in 1..35) {
                    messages.insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "Asha",
                            body = when (index) {
                                1 -> "needle oldest result"
                                35 -> "needle newest result"
                                else -> "ordinary message $index"
                            },
                            receivedAt = index.toLong(),
                            conversationKey = "chat-a",
                            isOutgoing = index == 35
                        )
                    )
                }
                messages.insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "Asha",
                        body = "literal 100%_done token",
                        receivedAt = 36L,
                        conversationKey = "chat-a"
                    )
                )

                for (index in 1..25) {
                    messages.insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "Asha",
                            body = "same timestamp $index",
                            receivedAt = 1000L,
                            conversationKey = "chat-a"
                        )
                    )
                }
                messages.insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "Ravi",
                        body = "needle belongs to another person",
                        receivedAt = 37L,
                        conversationKey = "chat-b"
                    )
                )
                messages.insert(
                    SocialMessage(
                        platform = "Instagram",
                        sender = "Asha IG",
                        body = "needle from Instagram",
                        receivedAt = 500L,
                        conversationKey = "chat-instagram"
                    )
                )
            }


            val firstPage = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "", -1, 11, null, null, null)
            }
            assertEquals(11, firstPage.size)
            assertEquals(1L, firstPage.map { it.receivedAt }.distinct().size.toLong())
            assertEquals(1000L, firstPage.first().receivedAt)
            assertEquals("WhatsApp", firstPage.first().platform)
            val cursor = firstPage.last()
            val secondPage = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "", -1, 11, cursor.receivedAt, cursor.messageId, null)
            }
            assertEquals(11, secondPage.size)
            assertEquals(1000L, secondPage.first().receivedAt)
            assertEquals(
                emptyList<Long>(),
                firstPage.map { it.messageId }.intersect(secondPage.map { it.messageId }.toSet()).toList()
            )
            assertEquals(true, secondPage.last().receivedAt < cursor.receivedAt ||
                (secondPage.last().receivedAt == cursor.receivedAt && secondPage.last().messageId < cursor.messageId))

            val incoming = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "needle", 0, 100, null, null, null)
            }
            assertEquals(listOf("needle oldest result"), incoming.map { it.body })

            val outgoing = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "needle", 1, 100, null, null, null)
            }
            assertEquals(listOf("needle newest result"), outgoing.map { it.body })

            val literalWildcard = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", escapeSqlLikeQuery("100%_done"), -1, 100, null, null, null)
            }
            assertEquals(listOf("literal 100%_done token"), literalWildcard.map { it.body })

            val platformSearch = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "WhatsApp", -1, 100, null, null, null)
            }
            assertEquals(61, platformSearch.size)

            val instagramOnly = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "", -1, 100, null, null, "Instagram")
            }
            assertEquals(listOf("needle from Instagram"), instagramOnly.map { it.body })
            assertEquals("Instagram", instagramOnly.single().platform)

            val instagramNeedle = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "needle", 0, 100, null, null, "Instagram")
            }
            assertEquals(listOf("needle from Instagram"), instagramNeedle.map { it.body })

            val whatsappOnly = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "", -1, 100, null, null, "WhatsApp")
            }
            assertEquals(61, whatsappOnly.size)

            val isolatedPerson = DatabaseAccess.scope.withAccess {
                archive.searchContactMessages("person-a", "another person", -1, 100, null, null, null)
            }
            assertEquals(emptyList<String>(), isolatedPerson.map { it.body })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }
    @Test
    fun linkedCommunicationPatternPagesIncludeOutgoingButExcludeOtherGroupParticipants() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "communication-pattern-pages-${UUID.randomUUID()}.db"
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
                archive.createContact(ContactIdentity("pattern-peer", "Peer", 1L, 1L))
                archive.upsertConversation("pattern-chat", "WhatsApp", "Peer group", 1L, 2L)
                archive.confirmParticipantContactLink(ParticipantContactLink("pattern-chat", "Peer", "pattern-peer", 2L))
                for (index in 1..520) {
                    messages.insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "Peer",
                            body = "incoming message $index",
                            receivedAt = 1_000L,
                            conversationKey = "pattern-chat"
                        )
                    )
                }
                for (index in 1..20) {
                    messages.insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "You",
                            body = "outgoing message $index",
                            receivedAt = 1_000L,
                            conversationKey = "pattern-chat",
                            isOutgoing = true
                        )
                    )
                }
                for (index in 1..30) {
                    messages.insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "Unlinked participant",
                            body = "unlinked message $index",
                            receivedAt = 1_000L,
                            conversationKey = "pattern-chat"
                        )
                    )
                }
            }

            val collected = mutableListOf<SocialMessage>()
            var beforeReceivedAt: Long? = null
            var beforeMessageId: Long? = null
            var page: List<SocialMessage>
            do {
                page = DatabaseAccess.scope.withAccess {
                    messages.contextMessagesForContactPage(
                        "pattern-peer", 250, beforeReceivedAt, beforeMessageId
                    )
                }
                collected += page
                page.lastOrNull()?.let { last ->
                    beforeReceivedAt = last.receivedAt
                    beforeMessageId = last.id
                }
            } while (page.size == 250)

            assertEquals(540, collected.size)
            assertEquals(540, collected.map { it.id }.distinct().size)
            assertEquals(collected.map { it.id }.sortedDescending(), collected.map { it.id })
            assertEquals(20, collected.count { it.isOutgoing })
            assertEquals(520, collected.count { !it.isOutgoing && it.sender == "Peer" })
            assertEquals(false, collected.any { it.sender == "Unlinked participant" })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun fullHistoryAnalysisPagesAreStableAcrossEqualTimestampsAndExcludeUnlinkedRows() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "person-analysis-pages-${UUID.randomUUID()}.db"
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
                archive.createContact(ContactIdentity("person-pages", "Peer", 1L, 1L))
                archive.upsertConversation("chat-pages", "WhatsApp", "Peer chat", 1L, 2L)
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-pages", "Peer", "person-pages", 2L))
                for (index in 1..520) {
                    messages.insert(
                        SocialMessage(
                            platform = "WhatsApp",
                            sender = "Peer",
                            body = "travel message $index",
                            receivedAt = 1_000L,
                            conversationKey = "chat-pages"
                        )
                    )
                }
                messages.insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "You",
                        body = "outgoing must be excluded",
                        receivedAt = 1_000L,
                        conversationKey = "chat-pages",
                        isOutgoing = true
                    )
                )
                messages.insert(
                    SocialMessage(
                        platform = "WhatsApp",
                        sender = "Unlinked participant",
                        body = "unlinked must be excluded",
                        receivedAt = 1_000L,
                        conversationKey = "chat-pages"
                    )
                )
            }

            val collectedIds = mutableListOf<Long>()
            var beforeReceivedAt: Long? = null
            var beforeMessageId: Long? = null
            var page: List<SocialMessage>
            do {
                page = DatabaseAccess.scope.withAccess {
                    archive.incomingMessagesForContactAnalysisPage(
                        "person-pages", 250, beforeReceivedAt, beforeMessageId
                    )
                }
                collectedIds += page.map { it.id }
                page.lastOrNull()?.let { last ->
                    beforeReceivedAt = last.receivedAt
                    beforeMessageId = last.id
                }
            } while (page.size == 250)

            assertEquals(520, collectedIds.size)
            assertEquals(520, collectedIds.distinct().size)
            assertEquals(collectedIds.sortedDescending(), collectedIds)
            assertEquals(520, DatabaseAccess.scope.withAccess {
                archive.incomingMessagesForContactAnalysisPage("person-pages", 600, null, null).size
            })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }

}
