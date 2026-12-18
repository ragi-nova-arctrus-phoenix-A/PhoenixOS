package app.socialos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Embedded
import androidx.room.Index
import androidx.room.PrimaryKey

/** One record per imported export. contentHash makes an identical export idempotent. */
@Entity(tableName = "source_imports", indices = [Index(value = ["contentHash"], unique = true)])
data class SourceImport(
    @PrimaryKey val importId: String,
    val platform: String,
    val conversationKey: String,
    val sourceLabel: String,
    val contentHash: String,
    val importedAt: Long,
    val messageCount: Int
)

@Entity(tableName = "conversations")
data class ArchivedConversation(
    @PrimaryKey val conversationKey: String,
    val platform: String,
    val displayLabel: String,
    val firstImportedAt: Long,
    val lastImportedAt: Long
)

@Entity(tableName = "conversation_participants", primaryKeys = ["conversationKey", "senderLabel"])
data class ConversationParticipant(
    val conversationKey: String,
    val senderLabel: String,
    val messageCount: Int
)

data class SenderMessageCount(
    val senderLabel: String,
    val messageCount: Int
)

/** A single persistent identity record, independent of imported chats. */
@Entity(tableName = "user_identity")
data class UserIdentity(
    @PrimaryKey val id: Int = 1,
    val preferredName: String,
    val createdAt: Long,
    val updatedAt: Long
)

/** Maps a sender label found in one conversation to the user's identity. */
@Entity(tableName = "participant_aliases", primaryKeys = ["conversationKey", "senderLabel"])
data class ParticipantAlias(
    val conversationKey: String,
    val senderLabel: String,
    val isSelf: Boolean,
    val confirmedAt: Long
)

/** Many-to-many provenance: a deduplicated message can originate in multiple imports. */
@Entity(tableName = "message_sources", primaryKeys = ["messageId", "importId"])
data class MessageSource(
    val messageId: Long,
    val importId: String
)


/** A user-confirmed person identity shared across one or more conversations. */
@Entity(tableName = "contact_identities")
data class ContactIdentity(
    @PrimaryKey val contactId: String,
    val displayName: String,
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "'phoenix'") val avatarKey: String = "phoenix",
    @ColumnInfo(defaultValue = "''") val phoneNumbers: String = "",
    @ColumnInfo(defaultValue = "''") val emailAddresses: String = "",
    @ColumnInfo(defaultValue = "''") val organization: String = "",
    @ColumnInfo(defaultValue = "''") val notes: String = ""
)

/** Explicitly links one sender label in one conversation to a canonical contact. */
@Entity(
    tableName = "participant_contact_links",
    primaryKeys = ["conversationKey", "senderLabel"],
    indices = [Index(value = ["contactId"])]
)
data class ParticipantContactLink(
    val conversationKey: String,
    val senderLabel: String,
    val contactId: String,
    val linkedAt: Long,
    val confirmation: String = "manual"
)

data class LinkedParticipant(
    val conversationKey: String,
    val conversationLabel: String,
    val senderLabel: String,
    val contactId: String,
    val contactName: String,
    val linkedAt: Long
)

data class ParticipantCandidate(
    val conversationKey: String,
    val conversationLabel: String,
    val senderLabel: String,
    val messageCount: Int,
    val linkedContactId: String?,
    val linkedContactName: String?
)


/** Bounded, local-only message preview for a person's confirmed linked conversations. */
data class ContactMessagePreview(
    val messageId: Long,
    val conversationKey: String,
    val platform: String,
    val conversationLabel: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val isOutgoing: Boolean
)

/** A relationship explicitly confirmed by the user; no group co-membership is treated as proof. */
@Entity(tableName = "relationship_links", primaryKeys = ["personAId", "personBId"])
data class RelationshipLink(
    val personAId: String,
    val personBId: String,
    val relationshipLabel: String,
    val note: String,
    val createdAt: Long
)


/** Incremental local-only cursor prevents re-analysing the entire conversation after every import. */
@Entity(tableName = "relationship_analysis_state")
data class RelationshipAnalysisState(
    @PrimaryKey val conversationKey: String,
    val lastMessageId: Long,
    val updatedAt: Long
)

/** An AI-proposed relationship kept separate from confirmed map links until user approval. */
@Entity(
    tableName = "relationship_suggestions",
    foreignKeys = [
        androidx.room.ForeignKey(entity = ContactIdentity::class, parentColumns = ["contactId"], childColumns = ["personAId"], onDelete = androidx.room.ForeignKey.CASCADE),
        androidx.room.ForeignKey(entity = ContactIdentity::class, parentColumns = ["contactId"], childColumns = ["personBId"], onDelete = androidx.room.ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["status", "createdAt"]), Index(value = ["personAId", "personBId", "status"])]
)
data class RelationshipSuggestion(
    @PrimaryKey val suggestionId: String,
    val personAId: String,
    val personBId: String,
    val relationshipLabel: String,
    val rationale: String,
    val status: String,
    val createdAt: Long,
    val reviewedAt: Long?
)

/** Exact archived-message evidence for a possible relationship; message deletion cascades. */
@Entity(
    tableName = "relationship_suggestion_evidence",
    primaryKeys = ["suggestionId", "messageId"],
    foreignKeys = [
        androidx.room.ForeignKey(entity = RelationshipSuggestion::class, parentColumns = ["suggestionId"], childColumns = ["suggestionId"], onDelete = androidx.room.ForeignKey.CASCADE),
        androidx.room.ForeignKey(entity = SocialMessage::class, parentColumns = ["id"], childColumns = ["messageId"], onDelete = androidx.room.ForeignKey.CASCADE),
        androidx.room.ForeignKey(entity = ContactIdentity::class, parentColumns = ["contactId"], childColumns = ["authorContactId"], onDelete = androidx.room.ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["messageId"]), Index(value = ["suggestionId"]), Index(value = ["authorContactId"])]
)
data class RelationshipSuggestionEvidence(
    val suggestionId: String,
    val messageId: Long,
    val conversationKey: String,
    val authorContactId: String,
    val senderLabel: String,
    val observedAt: Long
)

data class RelationshipSuggestionWithPeople(
    @Embedded val suggestion: RelationshipSuggestion,
    val personAName: String,
    val personBName: String,
    val evidenceCount: Int
)

data class RelationshipSuggestionEvidencePreview(
    val messageId: Long,
    val senderLabel: String,
    val observedAt: Long,
    val body: String
)

/** Locally generated or user-confirmed person statement with reviewable provenance. */
@Entity(
    tableName = "person_insights",
    foreignKeys = [androidx.room.ForeignKey(
        entity = ContactIdentity::class,
        parentColumns = ["contactId"],
        childColumns = ["contactId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["contactId"]), Index(value = ["status", "updatedAt"])]
)
data class PersonInsight(
    @PrimaryKey val insightId: String,
    val contactId: String,
    val category: String,
    val statement: String,
    val confidence: Float,
    val origin: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastObservedAt: Long
)

/** Exact archived-message provenance for a person insight. */
@Entity(
    tableName = "person_insight_evidence",
    primaryKeys = ["insightId", "messageId"],
    foreignKeys = [androidx.room.ForeignKey(
        entity = PersonInsight::class,
        parentColumns = ["insightId"],
        childColumns = ["insightId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["messageId"]), Index(value = ["insightId"])]
)
data class PersonInsightEvidence(
    val insightId: String,
    val messageId: Long,
    val conversationKey: String,
    val observedAt: Long
)


/** Latest machine-proposed replacement for a user-reviewed insight. Kept proposals remain stored to prevent repeat prompts. */
@Entity(tableName = "pending_person_insight_updates", foreignKeys = [androidx.room.ForeignKey(entity = PersonInsight::class, parentColumns = ["insightId"], childColumns = ["insightId"], onDelete = androidx.room.ForeignKey.CASCADE)], indices = [Index(value = ["status"])])
data class PendingPersonInsightUpdate(
    @PrimaryKey val insightId: String,
    val proposedStatement: String,
    val confidence: Float,
    val fingerprint: String,
    val observedAt: Long,
    val status: String
)

/** Evidence is kept separate until a proposal is accepted. */
@Entity(tableName = "pending_person_insight_update_evidence", primaryKeys = ["insightId", "messageId"], foreignKeys = [androidx.room.ForeignKey(entity = PendingPersonInsightUpdate::class, parentColumns = ["insightId"], childColumns = ["insightId"], onDelete = androidx.room.ForeignKey.CASCADE)], indices = [Index(value = ["messageId"]), Index(value = ["insightId"])])
data class PendingPersonInsightUpdateEvidence(
    val insightId: String,
    val messageId: Long,
    val conversationKey: String,
    val observedAt: Long
)

/** Snapshot of a previously accepted insight, retained locally when a proposal is accepted. */
@Entity(tableName = "person_insight_history", foreignKeys = [androidx.room.ForeignKey(entity = PersonInsight::class, parentColumns = ["insightId"], childColumns = ["insightId"], onDelete = androidx.room.ForeignKey.CASCADE)], indices = [Index(value = ["insightId", "archivedAt"])])
data class PersonInsightHistory(
    @PrimaryKey val historyId: String,
    val insightId: String,
    val statement: String,
    val confidence: Float,
    val origin: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastObservedAt: Long,
    val evidenceMessageIds: String,
    val archivedAt: Long
)


/** Metadata pointer to user-authorised media attached to an archived message. No media bytes are stored. */
@Entity(
    tableName = "archived_attachments",
    foreignKeys = [androidx.room.ForeignKey(
        entity = SocialMessage::class,
        parentColumns = ["id"],
        childColumns = ["messageId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["messageId"]), Index(value = ["conversationKey", "senderLabel"])]
)
data class ArchivedAttachment(
    @PrimaryKey val attachmentId: String,
    val messageId: Long,
    val conversationKey: String,
    val senderLabel: String,
    val platform: String,
    val mimeType: String,
    val fileName: String?,
    val sizeBytes: Long?,
    val durationMillis: Long?,
    val width: Int?,
    val height: Int?,
    /** Optional authorised content URI; never a copied media file or a network URL. */
    val sourceUri: String?,
    val analysisState: String,
    val createdAt: Long
)

/** Bounded joined projection used to add analysed media to selected message context. */
data class MediaContextRecord(
    val attachmentId: String,
    val messageId: Long,
    val senderLabel: String,
    val mimeType: String,
    val category: String,
    val description: String,
    val transcript: String?,
    val observedAt: Long
)

/** Compact derived result only; originals, thumbnails, frames and waveforms are never persisted. */
@Entity(
    tableName = "media_observations",
    foreignKeys = [androidx.room.ForeignKey(
        entity = ArchivedAttachment::class,
        parentColumns = ["attachmentId"],
        childColumns = ["attachmentId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["attachmentId"])]
)
data class MediaObservation(
    @PrimaryKey val observationId: String,
    val attachmentId: String,
    val category: String,
    val description: String,
    val transcript: String?,
    val analyzerId: String,
    val createdAt: Long
)


/** Progress marker for incremental, resumable indexing of every imported message in a conversation. */
@Entity(tableName = "conversation_memory_index")
data class ConversationMemoryIndex(
    @PrimaryKey val conversationKey: String,
    val lastIndexedMessageId: Long,
    val indexedMessageCount: Int,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val lastSignalIndexedMessageId: Long = 0
)

/** Aggregate local topic signal. It is a retrieval hint, not a claim about a person's traits. */
@Entity(
    tableName = "conversation_memory_terms",
    primaryKeys = ["conversationKey", "term"],
    indices = [Index(value = ["conversationKey", "occurrenceCount"])]
)
data class ConversationMemoryTerm(
    val conversationKey: String,
    val term: String,
    val occurrenceCount: Int,
    val latestObservedAt: Long,
    val latestEvidenceMessageId: Long
)

/** Exact message provenance for each indexed term; deleting a message cascades its evidence. */
@Entity(
    tableName = "conversation_memory_evidence",
    primaryKeys = ["conversationKey", "term", "messageId"],
    foreignKeys = [androidx.room.ForeignKey(
        entity = SocialMessage::class,
        parentColumns = ["id"],
        childColumns = ["messageId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["messageId"]), Index(value = ["conversationKey", "term"])]
)
data class ConversationMemoryEvidence(
    val conversationKey: String,
    val term: String,
    val messageId: Long,
    val observedAt: Long
)

/** Lightweight batch input; message bodies are not copied into the memory index. */
data class ConversationMemoryMessageTerms(
    val messageId: Long,
    val observedAt: Long,
    val terms: List<String>
)

/** Evidence-backed candidate marker for a plan, commitment, decision or date mention. */
@Entity(
    tableName = "conversation_memory_signals",
    primaryKeys = ["conversationKey", "signalType", "messageId"],
    foreignKeys = [androidx.room.ForeignKey(
        entity = SocialMessage::class,
        parentColumns = ["id"],
        childColumns = ["messageId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["messageId"]), Index(value = ["conversationKey", "signalType", "observedAt"])]
)
data class ConversationMemorySignal(
    val conversationKey: String,
    val signalType: String,
    val messageId: Long,
    val observedAt: Long,
    val confidence: Float
)

/** Separate resumable cursor for backfilling event signals after an app upgrade. */
data class ConversationMemoryMessageSignals(
    val messageId: Long,
    val observedAt: Long,
    val signalTypes: List<String>
)


/** Explicit user decision about whether an outgoing message is a trusted writing sample. */
@Entity(
    tableName = "writing_style_reviews",
    foreignKeys = [androidx.room.ForeignKey(
        entity = SocialMessage::class,
        parentColumns = ["id"],
        childColumns = ["messageId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["messageId"]), Index(value = ["decision", "reviewedAt"])]
)
data class WritingStyleReview(
    @PrimaryKey val messageId: Long,
    /** One of approved, rejected, or uncertain. Only approved samples enter the baseline. */
    val decision: String,
    val reviewedAt: Long
)


/** Aggregate-only persisted snapshot of the user's explicitly approved writing baseline. */
@Entity(tableName = "writing_style_profile_snapshot")
data class WritingStyleProfileSnapshot(
    @PrimaryKey val profileId: Int = 1,
    val messageCount: Int,
    val averageWords: Int,
    val shortMessagePercent: Int,
    val questionPercent: Int,
    val exclamationPercent: Int,
    val emojiMessagePercent: Int,
    val lowercaseStartPercent: Int,
    val greetingPercent: Int,
    /** SHA-256 of sorted approved message IDs; no message text is stored. */
    val sourceFingerprint: String,
    val updatedAt: Long
)
/** Result of deleting one source file while retaining messages still supplied by other imports. */
data class SourceImportDeletionResult(
    val deletedMessageCount: Int,
    val remainingSourceCount: Int,
    val conversationDeleted: Boolean
)

/** Counts unique messages to remove and shared messages that will survive source removal. */
data class SourceImportDeletionPreview(
    val uniqueMessageCount: Int,
    val sharedMessageCount: Int
)

/** A source file that contributes messages to a manually linked person's profile. */
data class ContactSourceImport(
    val importId: String,
    val platform: String,
    val sourceLabel: String,
    val importedAt: Long,
    val messageCount: Int,
    val conversationLabel: String,
    val senderLabel: String
)


/** Bounded, evidence-gated person context permitted in local reply prompts. */
data class PersonInsightPromptContext(
    val category: String,
    val statement: String,
    val confidence: Float,
    val origin: String,
    val pendingStatement: String? = null,
    val pendingObservedAt: Long? = null,
    val pendingEvidenceCount: Int = 0
)


/** A locally persisted assistant conversation, scoped to all chats, one chat, or one person. */
@Entity(tableName = "local_ai_chat_sessions")
data class LocalAiChatSession(
    @PrimaryKey val sessionId: String,
    val scopeType: String,
    val scopeLabel: String,
    val createdAt: Long,
    val updatedAt: Long
)

/** A single user or assistant turn. Message text stays inside the encrypted Room database. */
@Entity(
    tableName = "local_ai_chat_turns",
    foreignKeys = [androidx.room.ForeignKey(
        entity = LocalAiChatSession::class,
        parentColumns = ["sessionId"],
        childColumns = ["sessionId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [Index(value = ["sessionId", "turnIndex"], unique = true)]
)
data class LocalAiChatTurn(
    @PrimaryKey(autoGenerate = true) val turnId: Long = 0,
    val sessionId: String,
    val turnIndex: Int,
    val isUser: Boolean,
    val content: String,
    val createdAt: Long
)
