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
}
