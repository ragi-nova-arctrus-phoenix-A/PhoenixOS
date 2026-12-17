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
class MetaSenderIdentityDaoTest {
    @Test
    fun explicitSelfCorrectionUpdatesPreviouslyImportedMessages() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "meta-self-identity-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val messageDao = db.messageDao()
            DatabaseAccess.scope.withAccess {
                messageDao.insert(
                    SocialMessage(
                        platform = "Instagram",
                        sender = "Alice",
                        body = "Previously imported message",
                        receivedAt = 1_700_000_000_000L,
                        conversationKey = "meta-self-chat",
                        isOutgoing = false
                    )
                )
                messageDao.insert(
                    SocialMessage(
                        platform = "Instagram",
                        sender = "Bob",
                        body = "Other participant",
                        receivedAt = 1_700_000_000_001L,
                        conversationKey = "meta-self-chat",
                        isOutgoing = false
                    )
                )
                assertEquals(1, messageDao.markSenderOutgoing("meta-self-chat", "Alice"))
            }

            val messages = DatabaseAccess.scope.withAccess {
                messageDao.messagesForConversation("meta-self-chat")
            }
            assertEquals(true, messages.single { it.sender == "Alice" }.isOutgoing)
            assertEquals(false, messages.single { it.sender == "Bob" }.isOutgoing)
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }
}
