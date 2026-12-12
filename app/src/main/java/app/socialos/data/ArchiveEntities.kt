package app.socialos.data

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
