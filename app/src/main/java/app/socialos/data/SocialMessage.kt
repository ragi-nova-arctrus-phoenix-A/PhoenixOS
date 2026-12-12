package app.socialos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "social_messages", indices = [Index(value = ["conversationKey", "receivedAt", "sender", "body"], unique = true)])
data class SocialMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val conversationKey: String,
    @ColumnInfo(defaultValue = "0") val isOutgoing: Boolean = false
)
