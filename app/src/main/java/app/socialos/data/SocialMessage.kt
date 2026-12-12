package app.socialos.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "social_messages")
data class SocialMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val conversationKey: String
)
