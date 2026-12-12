package app.socialos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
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
    @ColumnInfo(defaultValue = "'phoenix'") val avatarKey: String = "phoenix"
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


/**
 * A locally generated or user-confirmed statement about a person.
 * origin is "observed", "inferred", or "user_confirmed"; status is "active",
 * "dismissed", or "corrected". Inferences must always retain evidence rows.
 */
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

/** Evidence links an insight to a specific archived message and conversation. */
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
