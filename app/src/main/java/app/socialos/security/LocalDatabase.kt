package app.socialos.security

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Index
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.socialos.data.ArchiveDao
import app.socialos.data.ArchivedConversation
import app.socialos.data.ConversationParticipant
import app.socialos.data.ContactIdentity
import app.socialos.data.MessageDao
import app.socialos.data.MessageSource
import app.socialos.data.ParticipantAlias
import app.socialos.data.ParticipantContactLink
import app.socialos.data.RelationshipLink
import app.socialos.data.RelationshipAnalysisState
import app.socialos.data.RelationshipSuggestion
import app.socialos.data.RelationshipSuggestionEvidence
import app.socialos.data.PersonInsight
import app.socialos.data.PersonInsightAnalysisWork
import app.socialos.data.PersonModelInsightWork
import app.socialos.data.PersonInsightEvidence
import app.socialos.data.PendingPersonInsightUpdate
import app.socialos.data.PendingPersonInsightUpdateEvidence
import app.socialos.data.PersonInsightHistory
import app.socialos.data.ArchivedAttachment
import app.socialos.data.MediaObservation
import app.socialos.data.ConversationMemoryIndex
import app.socialos.data.ConversationMemoryWork
import app.socialos.data.ConversationMemoryTerm
import app.socialos.data.ConversationMemoryEvidence
import app.socialos.data.ConversationMemorySignal
import app.socialos.data.WritingStyleReview
import app.socialos.data.WritingStyleProfileSnapshot
import app.socialos.data.LocalAiChatSession
import app.socialos.data.LocalAiChatTurn
import app.socialos.data.SocialMessage
import app.socialos.data.SourceImport
import app.socialos.data.UserIdentity
import net.sqlcipher.database.SupportFactory

@Database(
    entities = [
        SocialMessage::class,
        SourceImport::class,
        ArchivedConversation::class,
        ConversationParticipant::class,
        UserIdentity::class,
        ParticipantAlias::class,
        MessageSource::class,
        ContactIdentity::class,
        ParticipantContactLink::class,
        RelationshipLink::class,
        RelationshipAnalysisState::class,
        RelationshipSuggestion::class,
        RelationshipSuggestionEvidence::class,
        PersonInsight::class,
        PersonInsightAnalysisWork::class,
        PersonModelInsightWork::class,
        PersonInsightEvidence::class,
        PendingPersonInsightUpdate::class,
        PendingPersonInsightUpdateEvidence::class,
        PersonInsightHistory::class,
        ArchivedAttachment::class,
        MediaObservation::class,
        ConversationMemoryIndex::class,
        ConversationMemoryWork::class,
        ConversationMemoryTerm::class,
        ConversationMemoryEvidence::class,
        ConversationMemorySignal::class,
        WritingStyleReview::class,
        WritingStyleProfileSnapshot::class,
        LocalAiChatSession::class,
        LocalAiChatTurn::class
    ],
    version = 23,
    exportSchema = false
)
abstract class SocialDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun archiveDao(): ArchiveDao
}

object LocalDatabase {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE social_messages ADD COLUMN isOutgoing INTEGER NOT NULL DEFAULT 0")
            database.execSQL("DELETE FROM social_messages WHERE id NOT IN (SELECT MIN(id) FROM social_messages GROUP BY conversationKey, receivedAt, sender, body)")
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_social_messages_conversationKey_receivedAt_sender_body ON social_messages(conversationKey, receivedAt, sender, body)")
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS source_imports (
                    importId TEXT NOT NULL PRIMARY KEY,
                    platform TEXT NOT NULL,
                    conversationKey TEXT NOT NULL,
                    sourceLabel TEXT NOT NULL,
                    contentHash TEXT NOT NULL,
                    importedAt INTEGER NOT NULL,
                    messageCount INTEGER NOT NULL
                )
            """.trimIndent())
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_source_imports_contentHash ON source_imports(contentHash)")
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS conversations (
                    conversationKey TEXT NOT NULL PRIMARY KEY,
                    platform TEXT NOT NULL,
                    displayLabel TEXT NOT NULL,
                    firstImportedAt INTEGER NOT NULL,
                    lastImportedAt INTEGER NOT NULL
                )
            """.trimIndent())
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS conversation_participants (
                    conversationKey TEXT NOT NULL,
                    senderLabel TEXT NOT NULL,
                    messageCount INTEGER NOT NULL,
                    PRIMARY KEY(conversationKey, senderLabel)
                )
            """.trimIndent())
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS user_identity (
                    id INTEGER NOT NULL PRIMARY KEY,
                    preferredName TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
            """.trimIndent())
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS participant_aliases (
                    conversationKey TEXT NOT NULL,
                    senderLabel TEXT NOT NULL,
                    isSelf INTEGER NOT NULL,
                    confirmedAt INTEGER NOT NULL,
                    PRIMARY KEY(conversationKey, senderLabel)
                )
            """.trimIndent())
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS message_sources (
                    messageId INTEGER NOT NULL,
                    importId TEXT NOT NULL,
                    PRIMARY KEY(messageId, importId)
                )
            """.trimIndent())
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS contact_identities (
                    contactId TEXT NOT NULL PRIMARY KEY,
                    displayName TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
            """.trimIndent())
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS participant_contact_links (
                    conversationKey TEXT NOT NULL,
                    senderLabel TEXT NOT NULL,
                    contactId TEXT NOT NULL,
                    linkedAt INTEGER NOT NULL,
                    confirmation TEXT NOT NULL,
                    PRIMARY KEY(conversationKey, senderLabel)
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_participant_contact_links_contactId ON participant_contact_links(contactId)")
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS relationship_links (
                    personAId TEXT NOT NULL,
                    personBId TEXT NOT NULL,
                    relationshipLabel TEXT NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    PRIMARY KEY(personAId, personBId)
                )
            """.trimIndent())
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE contact_identities ADD COLUMN avatarKey TEXT NOT NULL DEFAULT 'phoenix'")
        }
    }


    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS person_insights (
                    insightId TEXT NOT NULL PRIMARY KEY,
                    contactId TEXT NOT NULL,
                    category TEXT NOT NULL,
                    statement TEXT NOT NULL,
                    confidence REAL NOT NULL,
                    origin TEXT NOT NULL,
                    status TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL,
                    lastObservedAt INTEGER NOT NULL,
                    FOREIGN KEY(contactId) REFERENCES contact_identities(contactId) ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_person_insights_contactId ON person_insights(contactId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_person_insights_status_updatedAt ON person_insights(status, updatedAt)")
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS person_insight_evidence (
                    insightId TEXT NOT NULL,
                    messageId INTEGER NOT NULL,
                    conversationKey TEXT NOT NULL,
                    observedAt INTEGER NOT NULL,
                    PRIMARY KEY(insightId, messageId),
                    FOREIGN KEY(insightId) REFERENCES person_insights(insightId) ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_person_insight_evidence_messageId ON person_insight_evidence(messageId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_person_insight_evidence_insightId ON person_insight_evidence(insightId)")
        }
    }


    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""CREATE TABLE IF NOT EXISTS pending_person_insight_updates (insightId TEXT NOT NULL PRIMARY KEY, proposedStatement TEXT NOT NULL, confidence REAL NOT NULL, fingerprint TEXT NOT NULL, observedAt INTEGER NOT NULL, status TEXT NOT NULL, FOREIGN KEY(insightId) REFERENCES person_insights(insightId) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_pending_person_insight_updates_status ON pending_person_insight_updates(status)")
            database.execSQL("""CREATE TABLE IF NOT EXISTS pending_person_insight_update_evidence (insightId TEXT NOT NULL, messageId INTEGER NOT NULL, conversationKey TEXT NOT NULL, observedAt INTEGER NOT NULL, PRIMARY KEY(insightId, messageId), FOREIGN KEY(insightId) REFERENCES pending_person_insight_updates(insightId) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_pending_person_insight_update_evidence_messageId ON pending_person_insight_update_evidence(messageId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_pending_person_insight_update_evidence_insightId ON pending_person_insight_update_evidence(insightId)")
            database.execSQL("""CREATE TABLE IF NOT EXISTS person_insight_history (historyId TEXT NOT NULL PRIMARY KEY, insightId TEXT NOT NULL, statement TEXT NOT NULL, confidence REAL NOT NULL, origin TEXT NOT NULL, status TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, lastObservedAt INTEGER NOT NULL, evidenceMessageIds TEXT NOT NULL, archivedAt INTEGER NOT NULL, FOREIGN KEY(insightId) REFERENCES person_insights(insightId) ON UPDATE NO ACTION ON DELETE CASCADE)""")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_person_insight_history_insightId_archivedAt ON person_insight_history(insightId, archivedAt)")
        }
    }


    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""CREATE TABLE IF NOT EXISTS archived_attachments (
                attachmentId TEXT NOT NULL PRIMARY KEY,
                messageId INTEGER NOT NULL,
                conversationKey TEXT NOT NULL,
                senderLabel TEXT NOT NULL,
                platform TEXT NOT NULL,
                mimeType TEXT NOT NULL,
                fileName TEXT,
                sizeBytes INTEGER,
                durationMillis INTEGER,
                width INTEGER,
                height INTEGER,
                sourceUri TEXT,
                analysisState TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                FOREIGN KEY(messageId) REFERENCES social_messages(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_archived_attachments_messageId ON archived_attachments(messageId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_archived_attachments_conversationKey_senderLabel ON archived_attachments(conversationKey, senderLabel)")
            database.execSQL("""CREATE TABLE IF NOT EXISTS media_observations (
                observationId TEXT NOT NULL PRIMARY KEY,
                attachmentId TEXT NOT NULL,
                category TEXT NOT NULL,
                description TEXT NOT NULL,
                transcript TEXT,
                analyzerId TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                FOREIGN KEY(attachmentId) REFERENCES archived_attachments(attachmentId) ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_media_observations_attachmentId ON media_observations(attachmentId)")
        }
    }


    private val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""CREATE TABLE IF NOT EXISTS conversation_memory_index (
                conversationKey TEXT NOT NULL PRIMARY KEY,
                lastIndexedMessageId INTEGER NOT NULL,
                indexedMessageCount INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )""".trimIndent())
            database.execSQL("""CREATE TABLE IF NOT EXISTS conversation_memory_terms (
                conversationKey TEXT NOT NULL,
                term TEXT NOT NULL,
                occurrenceCount INTEGER NOT NULL,
                latestObservedAt INTEGER NOT NULL,
                latestEvidenceMessageId INTEGER NOT NULL,
                PRIMARY KEY(conversationKey, term)
            )""".trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_memory_terms_conversationKey_occurrenceCount ON conversation_memory_terms(conversationKey, occurrenceCount)")
            database.execSQL("""CREATE TABLE IF NOT EXISTS conversation_memory_evidence (
                conversationKey TEXT NOT NULL,
                term TEXT NOT NULL,
                messageId INTEGER NOT NULL,
                observedAt INTEGER NOT NULL,
                PRIMARY KEY(conversationKey, term, messageId),
                FOREIGN KEY(messageId) REFERENCES social_messages(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_memory_evidence_messageId ON conversation_memory_evidence(messageId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_memory_evidence_conversationKey_term ON conversation_memory_evidence(conversationKey, term)")
        }
    }


    /** Keep derived memory aggregates consistent when users remove archived messages. */
    internal val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TRIGGER IF NOT EXISTS conversation_memory_before_message_delete
                BEFORE DELETE ON social_messages
                WHEN EXISTS (
                    SELECT 1 FROM conversation_memory_evidence
                    WHERE messageId = OLD.id AND term = '__indexed__'
                )
                BEGIN
                    UPDATE conversation_memory_index
                    SET indexedMessageCount = MAX(0, indexedMessageCount - 1),
                        updatedAt = CAST(strftime('%s','now') AS INTEGER) * 1000
                    WHERE conversationKey = OLD.conversationKey;
                END
            """.trimIndent())
            database.execSQL("""
                CREATE TRIGGER IF NOT EXISTS conversation_memory_after_message_delete
                AFTER DELETE ON social_messages
                BEGIN
                    DELETE FROM conversation_memory_terms
                    WHERE conversationKey = OLD.conversationKey
                      AND NOT EXISTS (
                        SELECT 1 FROM conversation_memory_evidence e
                        WHERE e.conversationKey = OLD.conversationKey
                          AND e.term = conversation_memory_terms.term
                          AND e.term != '__indexed__'
                      );
                    UPDATE conversation_memory_terms
                    SET occurrenceCount = (
                            SELECT COUNT(*) FROM conversation_memory_evidence e
                            WHERE e.conversationKey = OLD.conversationKey
                              AND e.term = conversation_memory_terms.term
                        ),
                        latestObservedAt = (
                            SELECT MAX(e.observedAt) FROM conversation_memory_evidence e
                            WHERE e.conversationKey = OLD.conversationKey
                              AND e.term = conversation_memory_terms.term
                        ),
                        latestEvidenceMessageId = (
                            SELECT e.messageId FROM conversation_memory_evidence e
                            WHERE e.conversationKey = OLD.conversationKey
                              AND e.term = conversation_memory_terms.term
                            ORDER BY e.observedAt DESC, e.messageId DESC LIMIT 1
                        )
                    WHERE conversationKey = OLD.conversationKey;
                END
            """.trimIndent())
        }
    }


    /** Adds source-linked event/plan/decision candidate markers without copying message text. */
    internal val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""CREATE TABLE IF NOT EXISTS conversation_memory_signals (
                conversationKey TEXT NOT NULL,
                signalType TEXT NOT NULL,
                messageId INTEGER NOT NULL,
                observedAt INTEGER NOT NULL,
                confidence REAL NOT NULL,
                PRIMARY KEY(conversationKey, signalType, messageId),
                FOREIGN KEY(messageId) REFERENCES social_messages(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_memory_signals_messageId ON conversation_memory_signals(messageId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_memory_signals_conversationKey_signalType_observedAt ON conversation_memory_signals(conversationKey, signalType, observedAt)")
        }
    }


    /** Adds an independent cursor to backfill new derived signals over already indexed history. */
    internal val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE conversation_memory_index ADD COLUMN lastSignalIndexedMessageId INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** Adds the explicit, encrypted review ledger for trusted writing-style samples. */
    internal val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS writing_style_reviews (
                    messageId INTEGER NOT NULL PRIMARY KEY,
                    decision TEXT NOT NULL,
                    reviewedAt INTEGER NOT NULL,
                    FOREIGN KEY(messageId) REFERENCES social_messages(id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_writing_style_reviews_messageId ON writing_style_reviews(messageId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_writing_style_reviews_decision_reviewedAt ON writing_style_reviews(decision, reviewedAt)")
        }
    }



    /** Adds imported address-book fields without changing existing local identities. */
    internal val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE contact_identities ADD COLUMN phoneNumbers TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE contact_identities ADD COLUMN emailAddresses TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE contact_identities ADD COLUMN organization TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE contact_identities ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
        }
    }

    /** Stores aggregate metrics and a one-way fingerprint of approved sample IDs. */
    internal val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""CREATE TABLE IF NOT EXISTS writing_style_profile_snapshot (
                profileId INTEGER NOT NULL PRIMARY KEY,
                messageCount INTEGER NOT NULL,
                averageWords INTEGER NOT NULL,
                shortMessagePercent INTEGER NOT NULL,
                questionPercent INTEGER NOT NULL,
                exclamationPercent INTEGER NOT NULL,
                emojiMessagePercent INTEGER NOT NULL,
                lowercaseStartPercent INTEGER NOT NULL,
                greetingPercent INTEGER NOT NULL,
                sourceFingerprint TEXT NOT NULL,
                updatedAt INTEGER NOT NULL
            )""".trimIndent())
        }
    }

    /** Adds a separate resumable queue for local-model-backed People observations. */
    internal val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS person_model_insight_work (
                    contactId TEXT NOT NULL PRIMARY KEY,
                    enqueuedAt INTEGER NOT NULL,
                    lastAnalyzedMessageId INTEGER NOT NULL,
                    attemptCount INTEGER NOT NULL,
                    lastAttemptAt INTEGER NOT NULL
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_person_model_insight_work_enqueuedAt ON person_model_insight_work(enqueuedAt)")
        }
    }

    /** Adds a durable, content-free queue for autonomous People-card analysis. */
    internal val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS person_insight_analysis_work (
                    contactId TEXT NOT NULL PRIMARY KEY,
                    enqueuedAt INTEGER NOT NULL,
                    lastAnalyzedMessageId INTEGER NOT NULL,
                    attemptCount INTEGER NOT NULL,
                    lastAttemptAt INTEGER NOT NULL
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_person_insight_analysis_work_enqueuedAt ON person_insight_analysis_work(enqueuedAt)")
        }
    }

    /** Adds a durable, content-free queue for resumable post-import archive indexing. */
    internal val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS conversation_memory_work (
                    conversationKey TEXT NOT NULL PRIMARY KEY,
                    enqueuedAt INTEGER NOT NULL,
                    attemptCount INTEGER NOT NULL,
                    lastAttemptAt INTEGER NOT NULL
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_memory_work_enqueuedAt ON conversation_memory_work(enqueuedAt)")
        }
    }

    /** Persists assistant turns locally so the user can return to an unfinished conversation. */
    internal val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""CREATE TABLE IF NOT EXISTS local_ai_chat_sessions (
                sessionId TEXT NOT NULL PRIMARY KEY,
                scopeType TEXT NOT NULL,
                scopeLabel TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )""".trimIndent())
            database.execSQL("""CREATE TABLE IF NOT EXISTS local_ai_chat_turns (
                turnId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                sessionId TEXT NOT NULL,
                turnIndex INTEGER NOT NULL,
                isUser INTEGER NOT NULL,
                content TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                FOREIGN KEY(sessionId) REFERENCES local_ai_chat_sessions(sessionId)
                    ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent())
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_local_ai_chat_turns_sessionId_turnIndex ON local_ai_chat_turns(sessionId, turnIndex)")
        }
    }

    /** Allows repeated same-minute messages while retaining per-occurrence import deduplication. */
    internal val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("DROP INDEX IF EXISTS index_social_messages_conversationKey_receivedAt_sender_body")
            database.execSQL("ALTER TABLE social_messages ADD COLUMN occurrenceIndex INTEGER NOT NULL DEFAULT 0")
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_social_messages_conversationKey_receivedAt_sender_body_occurrenceIndex ON social_messages(conversationKey, receivedAt, sender, body, occurrenceIndex)")
        }
    }


    /** Restores evidence-backed relationship suggestions on top of the durable People queue schema. */
    internal val MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""CREATE TABLE IF NOT EXISTS relationship_suggestions (
                suggestionId TEXT NOT NULL PRIMARY KEY,
                personAId TEXT NOT NULL,
                personBId TEXT NOT NULL,
                relationshipLabel TEXT NOT NULL,
                rationale TEXT NOT NULL,
                status TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                reviewedAt INTEGER,
                FOREIGN KEY(personAId) REFERENCES contact_identities(contactId) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(personBId) REFERENCES contact_identities(contactId) ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_relationship_suggestions_status_createdAt ON relationship_suggestions(status, createdAt)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_relationship_suggestions_personAId_personBId_status ON relationship_suggestions(personAId, personBId, status)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_relationship_suggestions_personBId ON relationship_suggestions(personBId)")
            database.execSQL("""CREATE TABLE IF NOT EXISTS relationship_suggestion_evidence (
                suggestionId TEXT NOT NULL,
                messageId INTEGER NOT NULL,
                conversationKey TEXT NOT NULL,
                authorContactId TEXT NOT NULL,
                senderLabel TEXT NOT NULL,
                observedAt INTEGER NOT NULL,
                PRIMARY KEY(suggestionId, messageId),
                FOREIGN KEY(suggestionId) REFERENCES relationship_suggestions(suggestionId) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(messageId) REFERENCES social_messages(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(authorContactId) REFERENCES contact_identities(contactId) ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS index_relationship_suggestion_evidence_messageId ON relationship_suggestion_evidence(messageId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_relationship_suggestion_evidence_suggestionId ON relationship_suggestion_evidence(suggestionId)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_relationship_suggestion_evidence_authorContactId ON relationship_suggestion_evidence(authorContactId)")
            database.execSQL("""CREATE TABLE IF NOT EXISTS relationship_analysis_state (
                conversationKey TEXT NOT NULL PRIMARY KEY,
                lastMessageId INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )""".trimIndent())
        }
    }


    /** Install the same delete triggers on version-22 databases; IF NOT EXISTS is migration-safe. */
    internal val MIGRATION_22_23 = object : Migration(22, 23) {
        override fun migrate(database: SupportSQLiteDatabase) {
            createConversationMemoryDeleteTriggers(database)
        }
    }


    /** Keep derived memory aggregates consistent for new databases and upgrades. */
    private fun createConversationMemoryDeleteTriggers(database: SupportSQLiteDatabase) {
        database.execSQL("""
            CREATE TRIGGER IF NOT EXISTS conversation_memory_before_message_delete
            BEFORE DELETE ON social_messages
            WHEN EXISTS (
                SELECT 1 FROM conversation_memory_evidence
                WHERE messageId = OLD.id AND term = '__indexed__'
            )
            BEGIN
                UPDATE conversation_memory_index
                SET indexedMessageCount = MAX(0, indexedMessageCount - 1),
                    updatedAt = CAST(strftime('%s','now') AS INTEGER) * 1000
                WHERE conversationKey = OLD.conversationKey;
            END
        """.trimIndent())
        database.execSQL("""
            CREATE TRIGGER IF NOT EXISTS conversation_memory_after_message_delete
            AFTER DELETE ON social_messages
            BEGIN
                DELETE FROM conversation_memory_terms
                WHERE conversationKey = OLD.conversationKey
                  AND NOT EXISTS (
                    SELECT 1 FROM conversation_memory_evidence e
                    WHERE e.conversationKey = OLD.conversationKey
                      AND e.term = conversation_memory_terms.term
                      AND e.term != '__indexed__'
                  );
                UPDATE conversation_memory_terms
                SET occurrenceCount = (
                        SELECT COUNT(*) FROM conversation_memory_evidence e
                        WHERE e.conversationKey = OLD.conversationKey
                          AND e.term = conversation_memory_terms.term
                    ),
                    latestObservedAt = (
                        SELECT MAX(e.observedAt) FROM conversation_memory_evidence e
                        WHERE e.conversationKey = OLD.conversationKey
                          AND e.term = conversation_memory_terms.term
                    ),
                    latestEvidenceMessageId = (
                        SELECT e.messageId FROM conversation_memory_evidence e
                        WHERE e.conversationKey = OLD.conversationKey
                          AND e.term = conversation_memory_terms.term
                        ORDER BY e.observedAt DESC, e.messageId DESC LIMIT 1
                    )
                WHERE conversationKey = OLD.conversationKey;
            END
        """.trimIndent())
    }

    @Volatile private var instance: SocialDatabase? = null
    @Volatile private var instanceDatabaseName: String? = null

    internal const val DATABASE_NAME = "phoenixos.db"

    /**
     * Closes the process-wide Room instance while the exclusive process-wide maintenance
     * lease is held. The next access lease lazily opens a fresh instance after maintenance.
     *
     * This cannot revoke escaped DAO references and is not, by itself, a safe file-swap
     * or restore coordinator.
     */
    internal fun closeForMaintenance() {
        DatabaseAccess.requireMaintenance()
        synchronized(this) {
            val current = instance ?: return
            current.close()
            instance = null
            instanceDatabaseName = null
        }
    }

    fun get(context: Context): SocialDatabase = get(context, DATABASE_NAME)

    /**
     * Internal named overload for instrumentation. It isolates the lifecycle test from
     * the production database while retaining the same process-wide admission gate.
     */
    internal fun get(context: Context, databaseName: String): SocialDatabase {
        require(databaseName.isNotBlank()) { "Database name must not be blank." }
        DatabaseAccess.requireAccess()
        return instance?.also {
            check(instanceDatabaseName == databaseName) {
                "A different process-wide Room database is already open."
            }
        } ?: synchronized(this) {
            instance?.also {
                check(instanceDatabaseName == databaseName) {
                    "A different process-wide Room database is already open."
                }
            } ?: run {
                val passphrase = DatabaseKeyStore.getOrCreatePassphrase(context)
                val factory = SupportFactory(passphrase)
                Room.databaseBuilder(context.applicationContext, SocialDatabase::class.java, databaseName)
                    .openHelperFactory(factory)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            createConversationMemoryDeleteTriggers(db)
                        }
                    })
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23)
                    .build()
                    .also {
                        instanceDatabaseName = databaseName
                        instance = it
                    }
            }
        }
    }
}