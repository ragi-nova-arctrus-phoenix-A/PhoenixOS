package app.socialos.security

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LocalDatabaseMigrationTest {

    private fun helper(version: Int, create: (SupportSQLiteDatabase) -> Unit): SupportSQLiteOpenHelper {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) = create(db)
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                })
                .build()
        )
    }

    @Test
    fun messageOccurrenceMigrationPreservesExistingRowsAndAllowsLegitimateRepeats() {
        val dbHelper = helper(20) { db ->
            db.execSQL("""
                CREATE TABLE social_messages (
                    id INTEGER NOT NULL PRIMARY KEY,
                    platform TEXT NOT NULL,
                    sender TEXT NOT NULL,
                    body TEXT NOT NULL,
                    receivedAt INTEGER NOT NULL,
                    conversationKey TEXT NOT NULL,
                    isOutgoing INTEGER NOT NULL DEFAULT 0
                )
            """.trimIndent())
            db.execSQL("CREATE UNIQUE INDEX index_social_messages_conversationKey_receivedAt_sender_body ON social_messages(conversationKey, receivedAt, sender, body)")
            db.execSQL("INSERT INTO social_messages VALUES (1,'WhatsApp','Alex','OK',1000,'chat',0)")
        }
        try {
            val db = dbHelper.writableDatabase
            LocalDatabase.MIGRATION_20_21.migrate(db)
            db.query("SELECT occurrenceIndex FROM social_messages WHERE id=1").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            db.execSQL("INSERT INTO social_messages (id,platform,sender,body,receivedAt,conversationKey,isOutgoing,occurrenceIndex) VALUES (2,'WhatsApp','Alex','OK',1000,'chat',0,1)")
            db.query("SELECT COUNT(*) FROM social_messages WHERE conversationKey='chat' AND receivedAt=1000 AND sender='Alex' AND body='OK'").use {
                assertTrue(it.moveToFirst())
                assertEquals(2, it.getInt(0))
            }
            val duplicateOccurrenceRejected = runCatching {
                db.execSQL("INSERT INTO social_messages (id,platform,sender,body,receivedAt,conversationKey,isOutgoing,occurrenceIndex) VALUES (3,'WhatsApp','Alex','OK',1000,'chat',0,1)")
            }.isFailure
            assertTrue(duplicateOccurrenceRejected)
        } finally {
            dbHelper.close()
        }
    }

    @Test
    fun deletingMessagesKeepsMemoryAggregatesConsistentAfterMigration() {
        val dbHelper = helper(10) { db ->
            db.execSQL("CREATE TABLE social_messages (id INTEGER NOT NULL PRIMARY KEY, conversationKey TEXT NOT NULL)")
            db.execSQL("CREATE TABLE conversation_memory_index (conversationKey TEXT NOT NULL PRIMARY KEY, lastIndexedMessageId INTEGER NOT NULL, indexedMessageCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE conversation_memory_evidence (conversationKey TEXT NOT NULL, term TEXT NOT NULL, messageId INTEGER NOT NULL, observedAt INTEGER NOT NULL, PRIMARY KEY(conversationKey,term,messageId), FOREIGN KEY(messageId) REFERENCES social_messages(id) ON DELETE CASCADE)")
            db.execSQL("CREATE TABLE conversation_memory_terms (conversationKey TEXT NOT NULL, term TEXT NOT NULL, occurrenceCount INTEGER NOT NULL, latestObservedAt INTEGER NOT NULL, latestEvidenceMessageId INTEGER NOT NULL, PRIMARY KEY(conversationKey,term))")
        }
        try {
            val db = dbHelper.writableDatabase
            db.execSQL("INSERT INTO social_messages VALUES (1,'chat')")
            db.execSQL("INSERT INTO social_messages VALUES (2,'chat')")
            db.execSQL("INSERT INTO conversation_memory_index VALUES ('chat',2,2,100)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','__indexed__',1,100)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','__indexed__',2,200)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','meeting',1,100)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','meeting',2,200)")
            db.execSQL("INSERT INTO conversation_memory_terms VALUES ('chat','meeting',2,200,2)")

            LocalDatabase.MIGRATION_10_11.migrate(db)

            db.execSQL("DELETE FROM social_messages WHERE id=2")
            db.query("SELECT indexedMessageCount FROM conversation_memory_index WHERE conversationKey='chat'").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            db.query("SELECT occurrenceCount,latestObservedAt,latestEvidenceMessageId FROM conversation_memory_terms WHERE conversationKey='chat' AND term='meeting'").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
                assertEquals(100L, it.getLong(1))
                assertEquals(1L, it.getLong(2))
            }

            db.execSQL("DELETE FROM social_messages WHERE id=1")
            db.query("SELECT indexedMessageCount FROM conversation_memory_index WHERE conversationKey='chat'").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM conversation_memory_terms WHERE conversationKey='chat' AND term='meeting'").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        } finally {
            dbHelper.close()
        }
    }

    @Test
    fun latestMigrationInstallsMemoryDeleteTriggersForExistingVersion22Databases() {
        val dbHelper = helper(22) { db ->
            db.execSQL("CREATE TABLE social_messages (id INTEGER NOT NULL PRIMARY KEY, conversationKey TEXT NOT NULL)")
            db.execSQL("CREATE TABLE conversation_memory_index (conversationKey TEXT NOT NULL PRIMARY KEY, lastIndexedMessageId INTEGER NOT NULL, indexedMessageCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE conversation_memory_evidence (conversationKey TEXT NOT NULL, term TEXT NOT NULL, messageId INTEGER NOT NULL, observedAt INTEGER NOT NULL, PRIMARY KEY(conversationKey,term,messageId), FOREIGN KEY(messageId) REFERENCES social_messages(id) ON DELETE CASCADE)")
            db.execSQL("CREATE TABLE conversation_memory_terms (conversationKey TEXT NOT NULL, term TEXT NOT NULL, occurrenceCount INTEGER NOT NULL, latestObservedAt INTEGER NOT NULL, latestEvidenceMessageId INTEGER NOT NULL, PRIMARY KEY(conversationKey,term))")
        }
        try {
            val db = dbHelper.writableDatabase
            db.execSQL("INSERT INTO social_messages VALUES (1,'chat')")
            db.execSQL("INSERT INTO social_messages VALUES (2,'chat')")
            db.execSQL("INSERT INTO conversation_memory_index VALUES ('chat',2,2,100)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','__indexed__',1,100)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','__indexed__',2,200)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','meeting',1,100)")
            db.execSQL("INSERT INTO conversation_memory_evidence VALUES ('chat','meeting',2,200)")
            db.execSQL("INSERT INTO conversation_memory_terms VALUES ('chat','meeting',2,200,2)")

            LocalDatabase.MIGRATION_22_23.migrate(db)
            db.execSQL("DELETE FROM social_messages WHERE id=2")
            db.query("SELECT indexedMessageCount FROM conversation_memory_index WHERE conversationKey='chat'").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            db.query("SELECT occurrenceCount,latestObservedAt,latestEvidenceMessageId FROM conversation_memory_terms WHERE conversationKey='chat' AND term='meeting'").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
                assertEquals(100L, it.getLong(1))
                assertEquals(1L, it.getLong(2))
            }
        } finally {
            dbHelper.close()
        }
    }

    @Test
    fun signalCursorMigrationPreservesExistingIndexAndStartsBackfillAtZero() {
        val dbHelper = helper(12) { db ->
            db.execSQL("CREATE TABLE conversation_memory_index (conversationKey TEXT NOT NULL PRIMARY KEY, lastIndexedMessageId INTEGER NOT NULL, indexedMessageCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            db.execSQL("INSERT INTO conversation_memory_index VALUES ('chat',900,120,123456)")
        }
        try {
            val db = dbHelper.writableDatabase
            LocalDatabase.MIGRATION_12_13.migrate(db)
            db.query("SELECT lastIndexedMessageId,indexedMessageCount,lastSignalIndexedMessageId FROM conversation_memory_index WHERE conversationKey='chat'").use {
                assertTrue(it.moveToFirst())
                assertEquals(900L, it.getLong(0))
                assertEquals(120, it.getInt(1))
                assertEquals(0L, it.getLong(2))
            }
            db.query("PRAGMA table_info(conversation_memory_index)").use { cursor ->
                val names = mutableSetOf<String>()
                while (cursor.moveToNext()) names += cursor.getString(1)
                assertTrue(names.contains("lastSignalIndexedMessageId"))
                assertFalse(names.contains("replacementCursor"))
            }
        } finally {
            dbHelper.close()
        }
    }

    @Test
    fun eventSignalMigrationCreatesIndexedCascadeLinkedEvidence() {
        val dbHelper = helper(11) { db ->
            db.execSQL("CREATE TABLE social_messages (id INTEGER NOT NULL PRIMARY KEY, conversationKey TEXT NOT NULL)")
            db.execSQL("INSERT INTO social_messages VALUES (42,'chat')")
        }
        try {
            val db = dbHelper.writableDatabase
            LocalDatabase.MIGRATION_11_12.migrate(db)
            db.execSQL("INSERT INTO conversation_memory_signals VALUES ('chat','plan',42,1234,0.65)")
            db.query("SELECT signalType,messageId,observedAt FROM conversation_memory_signals WHERE conversationKey='chat'").use {
                assertTrue(it.moveToFirst())
                assertEquals("plan", it.getString(0))
                assertEquals(42L, it.getLong(1))
                assertEquals(1234L, it.getLong(2))
            }
            db.execSQL("DELETE FROM social_messages WHERE id=42")
            db.query("SELECT COUNT(*) FROM conversation_memory_signals").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            db.query("PRAGMA index_list(conversation_memory_signals)").use {
                assertTrue(it.moveToFirst())
            }
        } finally {
            dbHelper.close()
        }
    }


    @Test
    fun writingStyleProfileSnapshotMigrationCreatesAggregateOnlyCache() {
        val dbHelper = helper(15) { }
        try {
            val db = dbHelper.writableDatabase
            LocalDatabase.MIGRATION_15_16.migrate(db)
            db.execSQL("INSERT INTO writing_style_profile_snapshot VALUES (1,40,8,25,10,5,15,30,20,'fingerprint',1234)")
            db.query("SELECT messageCount,averageWords,sourceFingerprint,updatedAt FROM writing_style_profile_snapshot WHERE profileId=1").use {
                assertTrue(it.moveToFirst())
                assertEquals(40, it.getInt(0))
                assertEquals(8, it.getInt(1))
                assertEquals("fingerprint", it.getString(2))
                assertEquals(1234L, it.getLong(3))
            }
            db.query("PRAGMA table_info(writing_style_profile_snapshot)").use { cursor ->
                val columns = mutableSetOf<String>()
                while (cursor.moveToNext()) columns += cursor.getString(1)
                assertTrue(columns.contains("sourceFingerprint"))
                assertFalse(columns.any { it.equals("messageBody", ignoreCase = true) })
            }
        } finally {
            dbHelper.close()
        }
    }

    @Test
    fun writingStyleReviewMigrationCreatesMessageLinkedDecisionLedger() {
        val dbHelper = helper(13) { db ->
            db.execSQL("CREATE TABLE social_messages (id INTEGER NOT NULL PRIMARY KEY, conversationKey TEXT NOT NULL)")
            db.execSQL("INSERT INTO social_messages VALUES (7,'chat')")
        }
        try {
            val db = dbHelper.writableDatabase
            LocalDatabase.MIGRATION_13_14.migrate(db)
            db.execSQL("INSERT INTO writing_style_reviews VALUES (7,'approved',1234)")
            db.query("SELECT decision,reviewedAt FROM writing_style_reviews WHERE messageId=7").use {
                assertTrue(it.moveToFirst())
                assertEquals("approved", it.getString(0))
                assertEquals(1234L, it.getLong(1))
            }
            db.execSQL("DELETE FROM social_messages WHERE id=7")
            db.query("SELECT COUNT(*) FROM writing_style_reviews").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            db.query("PRAGMA index_list(writing_style_reviews)").use {
                var count = 0
                while (it.moveToNext()) count++
                assertEquals(2, count)
            }
        } finally {
            dbHelper.close()
        }
    }


    @Test
    fun assistantChatMigrationCreatesEncryptedSessionTablesWithCascadeDelete() {
        val dbHelper = helper(16) { }
        try {
            val db = dbHelper.writableDatabase
            LocalDatabase.MIGRATION_16_17.migrate(db)
            db.execSQL("INSERT INTO local_ai_chat_sessions VALUES ('person:asha','person','Asha',100,200)")
            db.execSQL("INSERT INTO local_ai_chat_turns (sessionId,turnIndex,isUser,content,createdAt) VALUES ('person:asha',0,1,'Hello',101)")
            db.query("SELECT content,isUser FROM local_ai_chat_turns WHERE sessionId='person:asha'").use {
                assertTrue(it.moveToFirst())
                assertEquals("Hello", it.getString(0))
                assertEquals(1, it.getInt(1))
            }
            db.execSQL("DELETE FROM local_ai_chat_sessions WHERE sessionId='person:asha'")
            db.query("SELECT COUNT(*) FROM local_ai_chat_turns").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            db.query("PRAGMA index_list(local_ai_chat_turns)").use {
                assertTrue(it.moveToFirst())
            }
        } finally {
            dbHelper.close()
        }
    }

    @Test
    fun relationshipSuggestionMigrationCreatesEvidenceTablesAndIndexes() {
        val dbHelper = helper(21) { db ->
            db.execSQL("CREATE TABLE contact_identities (contactId TEXT NOT NULL PRIMARY KEY)")
            db.execSQL("CREATE TABLE social_messages (id INTEGER NOT NULL PRIMARY KEY)")
        }
        try {
            val db = dbHelper.writableDatabase
            LocalDatabase.MIGRATION_21_22.migrate(db)
            db.execSQL("INSERT INTO contact_identities VALUES ('person-a')")
            db.execSQL("INSERT INTO contact_identities VALUES ('person-b')")
            db.execSQL("INSERT INTO social_messages VALUES (7)")
            db.execSQL("""INSERT INTO relationship_suggestions
                (suggestionId,personAId,personBId,relationshipLabel,rationale,status,createdAt,reviewedAt)
                VALUES ('suggestion-1','person-a','person-b','Friend','Evidence from both people','pending',100,NULL)""")
            db.execSQL("""INSERT INTO relationship_suggestion_evidence
                (suggestionId,messageId,conversationKey,authorContactId,senderLabel,observedAt)
                VALUES ('suggestion-1',7,'chat','person-a','Alex',100)""")
            db.execSQL("DELETE FROM social_messages WHERE id=7")
            db.query("SELECT COUNT(*) FROM relationship_suggestion_evidence").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM relationship_suggestions").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            db.query("PRAGMA index_list(relationship_suggestions)").use { cursor ->
                val names = mutableSetOf<String>()
                while (cursor.moveToNext()) names += cursor.getString(1)
                assertTrue(names.contains("index_relationship_suggestions_personBId"))
            }
            db.query("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='relationship_analysis_state'").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            // The migration is safe to re-run for databases that already carried the mainline tables.
            LocalDatabase.MIGRATION_21_22.migrate(db)
        } finally {
            dbHelper.close()
        }
    }

    @Test
    fun fullWipeDestroysOnlyItsOwnWrappedDatabaseKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString().replace("-", "")
        val preferencesName = "phoenixos-wipe-test-$suffix"
        val alias = "phoenixos_wipe_test_$suffix"
        val databaseName = "phoenixos-wipe-test-$suffix.db"
        val backend = DatabaseKeyStoreBackend(preferencesName, alias, databaseName)
        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        try {
            val passphrase = backend.getOrCreatePassphrase(context)
            assertEquals(32, passphrase.size)
            passphrase.fill(0)
            assertTrue(preferences.contains("wrapped_db_key"))

            backend.destroyForFullWipe(context)

            assertTrue(preferences.all.isEmpty())
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            assertFalse(keyStore.containsAlias(alias))
        } finally {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
            preferences.edit().clear().commit()
            context.deleteDatabase(databaseName)
        }
    }

}
