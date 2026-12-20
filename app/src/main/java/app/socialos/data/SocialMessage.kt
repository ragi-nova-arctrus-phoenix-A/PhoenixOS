package app.socialos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "social_messages", indices = [Index(value = ["conversationKey", "receivedAt", "sender", "body", "occurrenceIndex"], unique = true)])
data class SocialMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val conversationKey: String,
    @ColumnInfo(defaultValue = "0") val isOutgoing: Boolean = false,
    @ColumnInfo(defaultValue = "0") val occurrenceIndex: Int = 0
)

/** Small projection for history evidence previews; never loads the full message row. */
data class InsightHistoryMessagePreview(
    val id: Long,
    val body: String,
    val receivedAt: Long,
    val bodyLength: Int,
    val sender: String,
    val conversationKey: String,
    val conversationLabel: String?
) {
    val isTruncated: Boolean
        get() = bodyLength > body.codePointCount(0, body.length)

    val displayBody: String
        get() = if (isTruncated) "$body… (excerpt)" else body
}
