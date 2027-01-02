package app.socialos.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
        ForeignKey(entity = ContactIdentity::class, parentColumns = ["contactId"], childColumns = ["personAId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ContactIdentity::class, parentColumns = ["contactId"], childColumns = ["personBId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["status", "createdAt"]), Index(value = ["personAId", "personBId", "status"]), Index(value = ["personBId"])]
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
        ForeignKey(entity = RelationshipSuggestion::class, parentColumns = ["suggestionId"], childColumns = ["suggestionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SocialMessage::class, parentColumns = ["id"], childColumns = ["messageId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ContactIdentity::class, parentColumns = ["contactId"], childColumns = ["authorContactId"], onDelete = ForeignKey.CASCADE)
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
    val authorContactId: String,
    val authorName: String,
    val conversationLabel: String,
    val observedAt: Long,
    val body: String
)
